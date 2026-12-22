package com.hypergrapher.flove.feature.games

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.testing.GameFixtures
import com.hypergrapher.flove.core.testing.GrowFixtures
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReviewM15UiTest {
    @get:Rule
    val rule = createComposeRule()

    // review M15 M2: the verdict comes after the dots have landed (900 ms, the partner's 300 ms later)
    @Test fun theVerdictWaitsForTheDots() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            FloveTheme {
                RoundContent(
                    RoundUiState(GrowFixtures.samePage, RoundPage.Reveal(0, false), GameFixtures.people, GameFixtures.playing),
                    RoundActions(),
                )
            }
        }
        rule.mainClock.advanceTimeBy(BEFORE_LANDING)
        rule.onAllNodesWithText(ALIGNED).assertCountEquals(0)
        rule.mainClock.advanceTimeBy(AFTER_LANDING)
        rule.onAllNodesWithText(ALIGNED).assertCountEquals(1)
    }

    private companion object {
        const val BEFORE_LANDING = 800L
        const val AFTER_LANDING = 1500L
        const val ALIGNED = "You're aligned"
    }
}
