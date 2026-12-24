@file:Suppress("MagicNumber") // places on the map, colours and pixels

package com.hypergrapher.flove.core.map

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.FloveColors
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.location.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * The real MapLibre map with real tiles. Screenshot tests draw a sketch instead, because the map needs OpenGL; this
 * runs on GitHub's emulators when the map changes (D-326).
 */
class RealMapTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private var shown by mutableStateOf(true)
    private var content by mutableStateOf(MapContent())
    private var map = FloveMapState()

    private val both =
        MapContent(
            faces =
                listOf(
                    MapFace("me", "Ada", AvatarTone.Me, GeoPoint(52.50, 13.40), live = true),
                    MapFace("partner", "Deniz", AvatarTone.Partner, GeoPoint(52.52, 13.41), label = "2 min ago"),
                ),
            circles = listOf(MapCircle("home", "Home", FloveIcons.Heart, GeoPoint(52.50, 13.40), radiusM = 300)),
        )

    private fun open(): ActivityScenario<ComponentActivity> =
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                FloveTheme { if (shown) FloveMap(map, Modifier.fillMaxSize(), content) }
            }
        }

    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun waitForMap() {
        val end = System.currentTimeMillis() + LOAD_MS
        while (map.status != MapStatus.Ready && System.currentTimeMillis() < end) Thread.sleep(LOOK_MS)
    }

    private fun picture(name: String): Bitmap {
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { dir ->
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return bitmap
    }

    private fun Bitmap.count(color: Color): Int {
        val want = color.toArgb()

        fun near(
            a: Int,
            shift: Int,
        ) = abs((a shr shift and 0xFF) - (want shr shift and 0xFF)) <= TOLERANCE
        val all = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
        return all.count { near(it, 16) && near(it, 8) && near(it, 0) }
    }

    @Test
    fun drawsBothOfUs() {
        content = both
        open().use {
            onMain { map.fit(both.points, animate = false) }
            waitForMap()
            Thread.sleep(SETTLE_MS)
            val seen = picture("both")
            assertEquals(MapStatus.Ready, map.status)
            assertTrue("my pin is not there", seen.count(FloveColors().violet2) > PIN_PIXELS)
            assertTrue("my partner's pin is not there", seen.count(FloveColors().rose) > PIN_PIXELS)
        }
    }

    /** What a phone does in a day: positions come and go, and the map is opened and left, also before it has loaded. */
    @Test
    fun survivesOpeningAndLeaving() {
        open().use {
            repeat(ROUNDS) { round ->
                onMain {
                    map = FloveMapState()
                    content = MapContent()
                    shown = true
                }
                Thread.sleep(LOOK_MS * (1 + round))
                onMain { content = both.copy(faces = both.faces.take(1)) }
                Thread.sleep(LOOK_MS)
                onMain {
                    content = both
                    map.fit(both.points)
                }
                Thread.sleep(LOOK_MS)
                onMain { content = MapContent(circles = both.circles) }
                Thread.sleep(LOOK_MS)
                onMain { shown = false }
                Thread.sleep(LOOK_MS)
            }
            picture("left")
        }
    }

    private companion object {
        const val LOAD_MS = 60_000L
        const val SETTLE_MS = 5_000L
        const val LOOK_MS = 400L
        const val ROUNDS = 8

        /** Android 8 gives a test a screenshot that is a little darker than the screen. */
        const val TOLERANCE = 24
        const val PIN_PIXELS = 1500
    }
}
