@file:Suppress("TooManyFunctions", "MagicNumber")

package com.hypergrapher.flove.core.testing.film

import android.app.Activity
import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.fetchImage
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.HeroPicture
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Records a screen as a video, one frame per 16 ms of the test clock, while [script] taps and scrolls it like a thumb
 * does. Next to `<name>.mp4` a `<name>.json` says where the thumb and the tracked parts are on every frame.
 *
 * Environment: FILM_OUT (folder; without it nothing runs), FILM_DPI (qualifier), FILM_ONLY (comma separated names).
 */
fun ComposeContentTestRule.film(
    name: String,
    heightDp: Int = 915,
    zone: String = "Europe/Istanbul",
    dpi: String = System.getenv("FILM_DPI") ?: "xxxhdpi",
    bars: Boolean = true,
    themed: Boolean = true,
    settleMillis: Long = 1_500L,
    content: @Composable () -> Unit,
    script: FilmScript.() -> Unit,
) {
    val out = File(System.getenv("FILM_OUT") ?: return).apply { mkdirs() }
    val only = System.getenv("FILM_ONLY").orEmpty().split(',').filter { it.isNotBlank() }
    if (only.isNotEmpty() && only.none { name.startsWith(it) }) return
    TimeZone.setDefault(TimeZone.getTimeZone(zone))
    RuntimeEnvironment.setQualifiers("+en-w412dp-h${heightDp}dp-notnight-$dpi")
    RuntimeEnvironment.setFontScale(1f)
    Settings.System.putString(
        RuntimeEnvironment.getApplication().contentResolver,
        Settings.System.TIME_12_24,
        "24",
    )
    val activity = (this as AndroidComposeTestRule<*, *>).activity as Activity
    if (bars) WindowCompat.setDecorFitsSystemWindows(activity.window, false)
    HeroPicture.load(RuntimeEnvironment.getApplication().resources)
    mainClock.autoAdvance = false
    setContent { if (themed) FloveTheme { content() } else content() }
    if (bars) dispatchBars(activity)
    val pass = FilmPass.current
    val suffix = if (pass == FilmPass.Plain) "" else "_${pass.name.lowercase()}"
    val camera = Camera(File(out, "$name$suffix.mp4"))
    val scene = FilmScript(this, activity, camera)
    try {
        scene.settle(settleMillis)
        scene.rolling = true
        scene.script()
    } finally {
        camera.close()
        File(out, "$name$suffix.json").writeText(scene.log.joinToString(",\n", "[\n", "\n]\n"))
        println("film $name$suffix: ${scene.log.size} frames, ${camera.millis / scene.log.size.coerceAtLeast(1)} ms each")
    }
}

private fun ComposeContentTestRule.dispatchBars(activity: Activity) {
    val density = activity.resources.displayMetrics.density
    val insets =
        WindowInsetsCompat
            .Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (40 * density).toInt(), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (20 * density).toInt()))
            .build()
    runOnUiThread { ViewCompat.dispatchApplyWindowInsets(activity.window.decorView, insets) }
    waitForIdle()
}

internal class Camera(
    private val file: File,
) {
    private var process: Process? = null
    private var pixels = IntArray(0)
    private var bytes: ByteBuffer = ByteBuffer.allocate(0)
    var millis = 0L

    fun shoot(bitmap: Bitmap) {
        val start = System.currentTimeMillis()
        val w = bitmap.width
        val h = bitmap.height
        if (process == null) {
            pixels = IntArray(w * h)
            bytes = ByteBuffer.allocate(w * h * 4).order(ByteOrder.LITTLE_ENDIAN)
            process = encoder(w, h)
        }
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        bytes.clear()
        bytes.asIntBuffer().put(pixels)
        process!!.outputStream.write(bytes.array())
        millis += System.currentTimeMillis() - start
    }

    private fun encoder(
        w: Int,
        h: Int,
    ): Process {
        val raw = "ffmpeg -y -v error -f rawvideo -pix_fmt bgra -s ${w}x$h -r 60 -i - -vf pad=ceil(iw/2)*2:ceil(ih/2)*2"
        val coded = "-c:v libx264 -preset veryfast -crf 10 -g 15 -pix_fmt yuv444p -color_range tv ${file.path}"
        return ProcessBuilder("$raw $coded".split(' '))
            .redirectErrorStream(true)
            .redirectOutput(File(file.path + ".log"))
            .start()
    }

    fun close() {
        val running = process ?: return
        running.outputStream.close()
        running.waitFor()
    }
}

/** What happens in front of the camera. Every call but [track] takes time and is recorded. */
class FilmScript internal constructor(
    private val rule: ComposeContentTestRule,
    private val activity: Activity,
    private val camera: Camera,
) {
    internal var rolling = false
    internal val log = mutableListOf<String>()
    private var thumb: Offset? = null
    private var lastThumb = Offset.Zero
    private val tracked = linkedMapOf<String, () -> SemanticsNodeInteraction?>()
    private val density get() = activity.resources.displayMetrics.density
    private val screen get() =
        Offset(
            activity.window.decorView.width
                .toFloat(),
            activity.window.decorView.height
                .toFloat(),
        )

    /** Writes the place of this part on every frame, for callouts. */
    fun track(
        id: String,
        find: () -> SemanticsNodeInteraction?,
    ) {
        tracked[id] = find
    }

    fun trackText(
        id: String,
        text: String,
    ) = track(id) { textOrNull(text) }

    fun text(text: String): SemanticsNodeInteraction = textOrNull(text) ?: error("not on screen: ${text.length} letters")

    fun textOrNull(text: String): SemanticsNodeInteraction? {
        val all = rule.onAllNodesWithText(text, substring = true)
        return if (all.fetchSemanticsNodes(false).isEmpty()) null else all[0]
    }

    fun described(text: String): SemanticsNodeInteraction = rule.onAllNodesWithContentDescription(text, substring = true)[0]

    fun hold(millis: Long) = repeat((millis / STEP).toInt().coerceAtLeast(1)) { step() }

    /** Lets pictures load and first animations end before the camera runs. */
    internal fun settle(millis: Long) {
        repeat((millis / STEP).toInt()) {
            step()
            if (it % 10 == 0) Thread.sleep(10)
        }
    }

    fun tap(
        node: SemanticsNodeInteraction,
        x: Float = 0.5f,
        y: Float = 0.5f,
        press: Long = 96,
    ) = tapAt(placeOf(node, x, y), press)

    fun tapAt(
        at: Offset,
        press: Long = 96,
    ) {
        down(at)
        hold(press)
        up()
    }

    fun placeOf(
        node: SemanticsNodeInteraction,
        x: Float = 0.5f,
        y: Float = 0.5f,
    ): Offset {
        val box = node.fetchSemanticsNode().boundsInRoot
        return Offset(box.left + box.width * x, box.top + box.height * y)
    }

    fun down(at: Offset) {
        rule.onRoot().performTouchInput { down(at) }
        thumb = at
    }

    fun move(to: Offset) {
        rule.onRoot().performTouchInput { moveTo(to, 0) }
        thumb = to
    }

    fun up() {
        rule.onRoot().performTouchInput { up() }
        lastThumb = thumb ?: lastThumb
        thumb = null
    }

    /** Moves the page by [dp] (up is positive) with a thumb that slows down before it lifts, so nothing flings. */
    fun scroll(
        dp: Float,
        millis: Long,
        x: Float = 0.62f,
        from: Float = if (dp > 0) 0.74f else 0.36f,
    ) {
        val start = Offset(screen.x * x, screen.y * from)
        drag(start, start - Offset(dp * density * 0.03f, dp * density), millis) { (1 - cos(PI * it).toFloat()) / 2 }
    }

    /** A quick push that lets go at speed; the page runs on by itself. */
    fun flick(
        dp: Float,
        millis: Long = 160,
        x: Float = 0.62f,
        from: Float = if (dp > 0) 0.7f else 0.4f,
    ) {
        val start = Offset(screen.x * x, screen.y * from)
        drag(start, start - Offset(dp * density * 0.05f, dp * density), millis) { 1 - cos(PI / 2 * it).toFloat() }
    }

    fun swipeX(
        dp: Float,
        millis: Long = 220,
        y: Float = 0.5f,
        from: Float = if (dp > 0) 0.8f else 0.2f,
        fling: Boolean = true,
    ) {
        val start = Offset(screen.x * from, screen.y * y)
        drag(start, start - Offset(dp * density, -dp * density * 0.04f), millis) {
            if (fling) 1 - cos(PI / 2 * it).toFloat() else sin(PI / 2 * it).toFloat()
        }
    }

    fun drag(
        from: Offset,
        to: Offset,
        millis: Long,
        ease: (Float) -> Float,
    ) {
        down(from)
        step()
        val steps = (millis / STEP).toInt().coerceAtLeast(2)
        for (i in 1..steps) {
            move(from + (to - from) * ease(i / steps.toFloat()))
            step()
        }
        up()
    }

    private fun step() {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(STEP, ignoreFrameDuration = true)
        ShadowLooper.shadowMainLooper().idleFor(STEP, TimeUnit.MILLISECONDS)
        rule.waitForIdle()
        if (rolling) capture()
    }

    private fun capture() {
        val start = System.currentTimeMillis()
        val image =
            activity.window.decorView.fetchImage(RoborazziOptions.RecordOptions(applyDeviceCrop = false))
                ?: error("no picture")
        camera.millis += System.currentTimeMillis() - start
        camera.shoot(image)
        image.recycle()
        val marks =
            tracked.entries.mapNotNull { (id, find) ->
                val box =
                    find()?.let { runCatching { it.fetchSemanticsNode() }.getOrNull() }?.let(::box)
                        ?: return@mapNotNull null
                "\"$id\":[$box]"
            }
        val at = thumb
        log +=
            "{\"down\":${at != null},\"x\":${(at ?: lastThumb).x.toInt()},\"y\":${(at ?: lastThumb).y.toInt()}," +
            "\"marks\":{${marks.joinToString(",")}}}"
    }

    private fun box(node: SemanticsNode): String {
        val at = node.positionInRoot
        return listOf(at.x.toInt(), at.y.toInt(), node.size.width, node.size.height).joinToString(",")
    }

    private companion object {
        const val STEP = 16L
    }
}
