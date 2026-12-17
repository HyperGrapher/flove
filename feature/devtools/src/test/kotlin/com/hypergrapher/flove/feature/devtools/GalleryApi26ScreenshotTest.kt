package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Review M20: the same gallery on Android 8.0 (API 26), the S7 Edge's version, where the glow fallback and other
 * pre-Android-9 paths draw differently from the API 35 screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [26])
class GalleryApi26ScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun capture(section: GallerySection) =
        composeRule.captureScreen("Gallery26_${section.name}", FloveDevice.TallSmall, FloveLocale.De) {
            Page { GallerySectionContent(section) }
        }

    @Composable
    private fun Page(content: @Composable () -> Unit) {
        Box(Modifier.background(FloveTheme.colors.bg)) { content() }
    }

    @Test fun buttons_small_de() = capture(GallerySection.Buttons)

    @Test fun cardsAndPills_small_de() = capture(GallerySection.CardsAndPills)

    @Test fun navigation_small_de() = capture(GallerySection.Navigation)

    @Test fun feedback_small_de() = capture(GallerySection.Feedback)
}
