package com.hypergrapher.flove.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.hypergrapher.flove.core.designsystem.FloveTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Review H1: an account that never paired stays in set-up, so its last step leads to Settings. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class OnboardingSettingsGearTest {
    @get:Rule val rule = createComposeRule()

    private var opened = 0
    private val actions = OnboardingActions(onOpenSettings = { opened++ })
    private val state = OnboardingUiState(loaded = true)

    private fun show(content: @Composable () -> Unit) = rule.setContent { FloveTheme { content() } }

    private fun gear() = rule.onNodeWithContentDescription("Settings")

    @Test
    fun thePairStepHasTheGear() {
        show { PairStep(actions, pane = {}) }
        gear().performClick()
        assertEquals(1, opened)
    }

    @Test
    fun theNameStepHasNone() {
        show { NameStep(state, actions) }
        gear().assertDoesNotExist()
    }

    @Test
    fun thePhotoStepHasNone() {
        show { PhotoStep(state, actions) }
        gear().assertDoesNotExist()
    }

    @Test
    fun theDateStepHasNone() {
        show { DateStep(state, actions) }
        gear().assertDoesNotExist()
    }
}
