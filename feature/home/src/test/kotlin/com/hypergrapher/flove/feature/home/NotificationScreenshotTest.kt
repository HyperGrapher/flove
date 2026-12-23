package com.hypergrapher.flove.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.DeckCard
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.QuestionKind
import com.hypergrapher.flove.core.model.TodayCardState
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class NotificationScreenshotTest {
    @get:Rule val rule = createComposeRule()

    @Test fun prompt_small_de() =
        rule.captureScreen("Home_NotificationPrompt", FloveDevice.Small, FloveLocale.De) {
            Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
                HomeContent(
                    HomeUiState(
                        myName = "Ada",
                        partnerName = "Deniz",
                        today = TodayCardUi(TodayCardState.Start, 0, 0, 4, QuestionKind.entries.map { DeckCard(it) }),
                    ),
                    showNotificationPrompt = true,
                    animate = false,
                )
            }
        }

    @Test fun prompt_modern_en() =
        rule.captureScreen("Home_NotificationPrompt", FloveDevice.Modern, FloveLocale.En) {
            Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
                HomeContent(
                    HomeUiState(
                        myName = "Ada",
                        partnerName = "Deniz",
                        today = TodayCardUi(TodayCardState.Start, 0, 0, 4, QuestionKind.entries.map { DeckCard(it) }),
                    ),
                    showNotificationPrompt = true,
                    animate = false,
                )
            }
        }
}
