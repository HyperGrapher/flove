package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Review M15, M3 and L18: what a swipe means, and that each button says the same as its swipe. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConsentSwiperTest {
    @get:Rule
    val rule = createComposeRule()

    @Test fun aSwipeMeansYesNoOrMaybeAndAShortMoveNothing() {
        assertEquals(Consent.Yes, Consent.ofSwipe(101f, 0f, FAR))
        assertEquals(Consent.No, Consent.ofSwipe(-101f, 0f, FAR))
        assertEquals(Consent.Maybe, Consent.ofSwipe(0f, -101f, FAR))
        assertEquals(Consent.Maybe, Consent.ofSwipe(110f, -120f, FAR))
        assertEquals(Consent.Yes, Consent.ofSwipe(120f, -110f, FAR))
        assertNull(Consent.ofSwipe(99f, -99f, FAR))
        assertNull(Consent.ofSwipe(0f, 300f, FAR))
    }

    @Test fun eachSwipeAndItsButtonGiveTheSameAnswer() {
        var card by mutableIntStateOf(0)
        val said = mutableListOf<Consent>()
        rule.setContent {
            FloveTheme {
                ConsentSwiper(
                    WISH,
                    "Area",
                    FloveIcons.Heart,
                    null,
                    { said += it },
                    { it.name },
                    Consent.Yes.color,
                    enterKey = card,
                )
            }
        }
        val swipes =
            mapOf(
                Consent.Yes to Offset(600f, 0f),
                Consent.No to Offset(-600f, 0f),
                Consent.Maybe to Offset(0f, -600f),
            )
        swipes.forEach { (consent, by) ->
            said.clear()
            card++
            rule.onNodeWithText(WISH).performTouchInput {
                down(center)
                repeat(STEPS) { moveBy(by / STEPS.toFloat()) }
                up()
            }
            rule.waitForIdle()
            card++
            rule.onNodeWithText(consent.name).performClick()
            rule.waitForIdle()
            assertEquals(listOf(consent, consent), said)
        }
    }

    private companion object {
        const val FAR = 100f
        const val STEPS = 8
        const val WISH = "A slow morning"
    }
}
