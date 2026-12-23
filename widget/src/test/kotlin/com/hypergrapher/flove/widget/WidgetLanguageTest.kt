package com.hypergrapher.flove.widget

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.ui.unit.DpSize
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.runComposition
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.testing.FeatureEnv
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Review M18 M5: a widget whose session is still running follows the app's new language. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS")
class WidgetLanguageTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private class Running(
        private val source: WidgetSource,
        private val first: WidgetMoment,
    ) : GlanceAppWidget() {
        override suspend fun provideGlance(
            context: Context,
            id: GlanceId,
        ) = provideContent { LiveWidget(context, WidgetKind.Days, source, first) { _, _ -> } }
    }

    @Test
    @OptIn(ExperimentalGlanceApi::class)
    fun `a running widget draws the new language after an update`() {
        val env = FeatureEnv(context, TestScope(), signedIn = false)
        val source = WidgetSource(context, env.widgetData, env.clock)
        runBlocking {
            val widget = Running(source, source.moments.first())
            var drawn = 0
            withTimeout(TIMEOUT_MILLIS) {
                widget
                    .runComposition(context, sizes = listOf(DpSize(WidgetKind.Days.preview.width, HEIGHT)))
                    .onEach { views ->
                        if (drawn++ == 0) {
                            check(says(views, "Sign in to Flove to fill this. Open Flove"))
                            RuntimeEnvironment.setQualifiers("+de-rDE")
                            source.touch()
                        }
                        // the face's own words, not only the label around them
                    }.first { says(it, "Melde dich in Flove an. Flove öffnen") }
            }
        }
    }

    private fun says(
        views: RemoteViews,
        text: String,
    ) = descriptions(views.apply(context, FrameLayout(context))).any { text in it }

    private fun descriptions(view: View): List<String> =
        listOfNotNull(view.contentDescription?.toString()) +
            (view as? ViewGroup)
                ?.let { group -> (0 until group.childCount).flatMap { descriptions(group.getChildAt(it)) } }
                .orEmpty()

    private companion object {
        const val TIMEOUT_MILLIS = 30_000L
        val HEIGHT = WidgetKind.Days.preview.height
    }
}
