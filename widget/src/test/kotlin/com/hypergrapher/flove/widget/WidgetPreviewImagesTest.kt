package com.hypergrapher.flove.widget

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.unit.Dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import com.github.takahirom.roborazzi.captureRoboImage
import com.hypergrapher.flove.core.model.widget.WidgetStyle
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.TimeZone

/**
 * What the widget picker shows below Android 15. The pictures in `res` are the goldens of this test: recording
 * makes them new, verifying notices when a widget looks different from its preview.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WidgetPreviewImagesTest {
    private val before = TimeZone.getDefault()

    @Before
    fun berlin() = TimeZone.setDefault(TimeZone.getTimeZone(Boards.zone))

    @After
    fun back() = TimeZone.setDefault(before)

    private class Sample(
        private val kind: WidgetKind,
        private val language: Context,
    ) : GlanceAppWidget() {
        override val sizeMode = SizeMode.Exact

        override suspend fun provideGlance(
            context: Context,
            id: GlanceId,
        ) = provideContent {
            val board = WidgetSource.sample(language, Boards.now, Boards.zone)
            WidgetLayer(language, kind, board, WidgetStyle.Love, FacePhotos(), null)
        }
    }

    @Test
    fun english() = draw("en-rUS", "drawable-nodpi")

    @Test
    fun german() = draw("de-rDE", "drawable-de-nodpi")

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    private fun draw(
        language: String,
        folder: String,
    ) {
        RuntimeEnvironment.setQualifiers("+$language-xxhdpi")
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()

        fun Dp.px() = (value * activity.resources.displayMetrics.density).toInt()
        WidgetKind.entries.forEach { kind ->
            val views = runBlocking { Sample(kind, activity).compose(activity, size = kind.preview) }
            val host = FrameLayout(activity)
            host.addView(views.apply(activity, host))
            val width = kind.preview.width.px()
            val height = kind.preview.height.px()
            host.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
            )
            host.layout(0, 0, width, height)
            val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            host.draw(Canvas(picture))
            picture.captureRoboImage(File("src/main/res/$folder/widget_preview_${kind.name.lowercase()}.png"))
        }
    }
}
