package com.hypergrapher.flove.feature.memories

import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.hypergrapher.flove.core.designsystem.FloveTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Review M11 H3: a swipe moves to the next photo; once zoomed, a drag pans instead. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MemoryPhotosGestureTest {
    @get:Rule val rule = createComposeRule()

    private val photos = MemoryFixtures.both.photos.take(3)

    private fun show() =
        rule.setContent {
            FloveTheme {
                MemoryPhotosContent(photos = photos, urls = emptyMap(), startIndex = 0, onBack = {})
            }
        }

    @Test
    fun aSwipeWithoutZoomMovesToTheNextPhoto() {
        show()
        rule.onNodeWithText("1 / 3").assertExists()

        rule.onRoot().performTouchInput { swipeLeft() }
        rule.waitForIdle()

        rule.onNodeWithText("2 / 3").assertExists()
    }

    @Test
    fun afterAZoomADragPansAndStaysOnThePhoto() {
        show()

        rule.onRoot().performTouchInput { doubleClick() }
        rule.waitForIdle()
        rule.onRoot().performTouchInput { swipeLeft() }
        rule.waitForIdle()

        rule.onNodeWithText("1 / 3").assertExists()
    }
}
