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
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class HomeStreakScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun home(streakCurrent: Int?) =
        HomeUiState(
            myName = "Ada",
            partnerName = "Deniz",
            togetherSince = LocalDate.of(2025, 10, 30),
            daysTogether = 416,
            today = TodayCardUi(TodayCardState.Start, 0, 0, 4, QuestionKind.entries.map { DeckCard(it) }),
            streakCurrent = streakCurrent,
        )

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: HomeUiState,
    ) = rule.captureScreen(name, device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { HomeContent(state, animate = false) }
    }

    @Test fun streak_modern_en() = shoot("Home_Streak", FloveDevice.Modern, FloveLocale.En, home(18))

    @Test fun streak_small_de() = shoot("Home_Streak", FloveDevice.Small, FloveLocale.De, home(18))
}
