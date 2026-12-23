package com.hypergrapher.flove.widget

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import com.github.takahirom.roborazzi.captureRoboImage
import com.hypergrapher.flove.core.model.widget.WidgetBoard
import com.hypergrapher.flove.core.model.widget.WidgetNext
import com.hypergrapher.flove.core.model.widget.WidgetQuestions
import com.hypergrapher.flove.core.model.widget.WidgetStyle
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.time.LocalDate
import java.util.TimeZone

/** The widgets as a launcher gets them: the real RemoteViews, inflated on a wallpaper. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WidgetRemoteViewsTest {
    private val before = TimeZone.getDefault()

    @Before
    fun berlin() = TimeZone.setDefault(TimeZone.getTimeZone(Boards.zone))

    @After
    fun back() = TimeZone.setDefault(before)

    private class Fixed(
        private val shown: Shown,
        private val language: Context,
    ) : GlanceAppWidget() {
        override val sizeMode = SizeMode.Exact

        override suspend fun provideGlance(
            context: Context,
            id: GlanceId,
        ) = provideContent {
            WidgetLayer(language, shown.kind, shown.board, shown.style, FacePhotos(), shown.note)
        }
    }

    private class Shown(
        val kind: WidgetKind,
        val board: WidgetBoard,
        val style: WidgetStyle,
        val size: DpSize,
        val note: NudgeNote? = null,
    )

    @Test fun love() = both("love") { four(WidgetStyle.Love, it) }

    @Test fun glass() = both("glass") { four(WidgetStyle.Glass, it) }

    @Test fun warm() = both("warm") { four(WidgetStyle.Warm, it) }

    @Test fun moments() =
        both("moments") { small ->
            val square = square(small)
            val strip = strip(small)
            val board = Boards.together
            val today = Boards.next(WidgetNext.Countdown.Today, "Dinner by the river", LocalDate.of(2026, 12, 16))
            listOf(
                Shown(WidgetKind.Countdown, board.copy(next = today), WidgetStyle.Love, square),
                Shown(WidgetKind.Countdown, board.copy(next = null), WidgetStyle.Glass, square),
                Shown(
                    WidgetKind.Feeling,
                    board.copy(nudgedAt = Boards.now.minus(Duration.ofMinutes(5))),
                    WidgetStyle.Love,
                    strip,
                ),
                Shown(WidgetKind.Feeling, board, WidgetStyle.Love, strip, NudgeNote.Sent),
                Shown(WidgetKind.Feeling, board, WidgetStyle.Warm, strip, NudgeNote.Failed),
                Shown(WidgetKind.Feeling, board.copy(feeling = null), WidgetStyle.Glass, strip),
                Shown(
                    WidgetKind.Questions,
                    board.copy(questions = WidgetQuestions.AllOpen(Boards.cards(4, 4))),
                    WidgetStyle.Love,
                    strip,
                ),
            )
        }

    @Test fun empty() =
        both("empty") { small ->
            WidgetKind.entries.map {
                val board = if (it.ordinal % 2 == 0) WidgetBoard.SignedOut else WidgetBoard.NotPaired
                Shown(it, board, WidgetStyle.Love, if (it.ordinal < 2) square(small) else strip(small))
            }
        }

    /**
     * Review M18 M3: the pictures of one update, portrait and landscape, stay under 3 MB even at the largest sizes, on
     * the densest phones.
     */
    @Test
    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    fun `the pictures of the largest widgets stay within a launcher's budget`() {
        RuntimeEnvironment.setQualifiers("+en-rUS-w411dp-h891dp-640dpi")
        val controller = Robolectric.buildActivity(Activity::class.java)
        controller.get().setTheme(android.R.style.Theme_Material_NoActionBar)
        val activity = controller.setup().get()
        val strips = listOf(DpSize(420.dp, 120.dp), DpSize(120.dp, 420.dp))
        val squares = listOf(DpSize(250.dp, 250.dp), DpSize(300.dp, 200.dp))
        WidgetKind.entries.forEach { kind ->
            val bytes =
                (if (kind.preview.width > 200.dp) strips else squares).sumOf { size ->
                    val shown = Shown(kind, Boards.together, WidgetStyle.Love, size)
                    val views = runBlocking { Fixed(shown, activity).compose(activity, size = size) }
                    val view = views.apply(activity, FrameLayout(activity))
                    pictures(view).distinct().sumOf { it.allocationByteCount }
                }
            assertTrue("$kind: no pictures found", bytes > 0)
            assertTrue("$kind sends $bytes bytes of pictures", bytes < BUDGET)
        }
    }

    private fun pictures(view: View): List<Bitmap> =
        when (view) {
            is ImageView -> listOfNotNull((view.drawable as? BitmapDrawable)?.bitmap)
            is ViewGroup -> (0 until view.childCount).flatMap { pictures(view.getChildAt(it)) }
            else -> emptyList()
        }

    /** Android 8: no corner from the system, the one in the picture has to do. */
    @Test
    @Config(sdk = [26])
    fun oreo() = shoot("oreo", FloveDevice.Small, FloveLocale.De, four(WidgetStyle.Love, true))

    private fun square(small: Boolean) = if (small) DpSize(156.dp, 150.dp) else DpSize(182.dp, 186.dp)

    private fun strip(small: Boolean) = if (small) DpSize(328.dp, 70.dp) else DpSize(379.dp, 88.dp)

    private fun four(
        style: WidgetStyle,
        small: Boolean,
    ) = WidgetKind.entries.map {
        Shown(
            it,
            Boards.together,
            style,
            if (it.ordinal <
                2
            ) {
                square(small)
            } else {
                strip(small)
            },
        )
    }

    private fun both(
        name: String,
        shown: (Boolean) -> List<Shown>,
    ) {
        shoot(name, FloveDevice.Modern, FloveLocale.En, shown(false))
        shoot(name, FloveDevice.Small, FloveLocale.De, shown(true))
    }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        widgets: List<Shown>,
    ) {
        RuntimeEnvironment.setQualifiers("+${locale.id}-${device.qualifiers}")
        val controller = Robolectric.buildActivity(Activity::class.java)
        controller.get().setTheme(android.R.style.Theme_Material_NoActionBar)
        val activity = controller.setup().get()
        val density = activity.resources.displayMetrics.density
        val gap = (GAP * density).toInt()

        fun row() = LinearLayout(activity).apply { setPadding(gap, gap, 0, 0) }
        val column = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val squares = row()
        column.addView(squares)
        widgets.forEach { shown ->
            val views = runBlocking { Fixed(shown, activity).compose(activity, size = shown.size) }
            val host = FrameLayout(activity)
            host.addView(views.apply(activity, host))
            val params =
                LinearLayout.LayoutParams(
                    (shown.size.width.value * density).toInt(),
                    (shown.size.height.value * density).toInt(),
                )
            params.marginEnd = gap
            val wide = shown.size.width > shown.size.height * 2
            (if (wide) row().also(column::addView) else squares).addView(host, params)
        }
        val wall =
            FrameLayout(activity).apply {
                addView(
                    ImageView(activity).apply {
                        setImageResource(com.hypergrapher.flove.core.designsystem.R.drawable.home_hero_bg)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                    },
                )
                addView(column)
            }
        activity.setContentView(wall)
        wall.captureRoboImage("screenshots/Widgets_${name}_${device.id}_${locale.id}.png")
    }

    private companion object {
        const val GAP = 14
        const val BUDGET = 3 * 1024 * 1024
    }
}
