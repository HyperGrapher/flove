package com.hypergrapher.flove.core.premium

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.PremiumState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PremiumGateTest {
    @get:Rule val rule = createComposeRule()

    private val premium = PremiumState(true, PremiumSource.Test, null)

    @Test
    fun premiumCouplesSeeTheContent() {
        rule.setContent {
            FloveTheme { PremiumGate(premium, PremiumFeature.QuestionHistory, onOpenPremium = {}) { Text("secret") } }
        }
        rule.onNodeWithText("secret").assertIsDisplayed()
    }

    @Test
    fun freeCouplesSeeTheTeaserAndItOpensPremiumWithTheFeature() {
        var opened: PremiumFeature? = null
        rule.setContent {
            FloveTheme {
                PremiumGate(PremiumState.Free, PremiumFeature.QuestionHistory, onOpenPremium = { opened = it }) {
                    Text("secret")
                }
            }
        }
        rule.onNodeWithText("secret").assertDoesNotExist()
        rule.onNodeWithText("Premium").assertIsDisplayed()
        rule.onNodeWithText("See Premium").performClick()
        assertEquals(PremiumFeature.QuestionHistory, opened)
    }

    @Test
    fun limitErrorsMapToTheirKind() {
        assertEquals(LimitKind.Appreciations, FloveError.LimitReached("appreciations").limitKindOrNull())
        assertEquals(LimitKind.SealedLetters, FloveError.LimitReached("sealed_letters").limitKindOrNull())
        assertEquals(LimitKind.Photos, FloveError.LimitReached("photos").limitKindOrNull())
        assertEquals(LimitKind.Other, FloveError.LimitReached("something_new").limitKindOrNull())
        assertNull(FloveError.PremiumRequired.limitKindOrNull())
    }

    @Test
    fun everyFeatureIdRoundTrips() {
        PremiumFeature.entries.forEach { assertEquals(it, PremiumFeature.fromId(it.id)) }
        assertNull(PremiumFeature.fromId("nope"))
    }
}
