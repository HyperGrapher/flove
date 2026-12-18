package com.hypergrapher.flove.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.TodayCardState
import com.hypergrapher.flove.core.model.rituals.MoodEntry
import com.hypergrapher.flove.core.model.rituals.TonightState
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class HomeRitualsScreenshotTest {
    @get:Rule val rule = createComposeRule()

    /** Two hours ago, so the relative time reads the same whenever the test runs. */
    private val moodAt = Instant.now().minusSeconds(2 * 60 * 60)

    private fun home(tonight: TonightState) =
        HomeUiState(
            myName = "Ada",
            partnerName = "Deniz",
            togetherSince = LocalDate.of(2025, 10, 30),
            daysTogether = 412,
            today = TodayCardUi(TodayCardState.Start, 0, 0, 4),
            tonight = tonight,
            nudgesToday = 3,
        )

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: HomeUiState,
    ) = rule.captureScreen(name, device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { HomeContent(state, animate = false) }
    }

    private val partnerMoodOnly =
        TonightState(LocalDate.of(2026, 12, 18), null, false, null, null, null, MoodEntry("tired", moodAt))

    @Test fun rituals_modern_en() = shoot("Home_Rituals", FloveDevice.Modern, FloveLocale.En, home(partnerMoodOnly))

    @Test fun rituals_small_de() = shoot("Home_Rituals", FloveDevice.Small, FloveLocale.De, home(partnerMoodOnly))

    @Test fun ritualsNothingYet_small_de() =
        shoot(
            "Home_RitualsNothingYet",
            FloveDevice.Small,
            FloveLocale.De,
            home(TonightState(LocalDate.of(2026, 12, 18), null, false, null, null, null, null)),
        )
}
