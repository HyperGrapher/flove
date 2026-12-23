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
import com.hypergrapher.flove.core.model.rituals.Feeling
import com.hypergrapher.flove.core.model.rituals.FeelingsState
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

    /** A fixed moment, so "since 14:20" reads the same whenever the test runs. */
    private val moodAt = Instant.parse("2026-12-18T14:20:00Z")

    private fun home(
        tonight: TonightState,
        feelings: FeelingsState = FeelingsState(),
    ) = HomeUiState(
        myName = "Ada",
        partnerName = "Deniz",
        togetherSince = LocalDate.of(2025, 10, 30),
        daysTogether = 412,
        today = TodayCardUi(TodayCardState.Start, 0, 0, 4, QuestionKind.entries.map { DeckCard(it) }),
        tonight = tonight,
        nudgesToday = 3,
        feelings = feelings,
    )

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: HomeUiState,
    ) = rule.captureScreen(name, device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { HomeContent(state, animate = false) }
    }

    private val noRating = TonightState(LocalDate.of(2026, 12, 18), null, false, null, null)
    private val partnerTired = FeelingsState(partner = Feeling("tired", moodAt, moodAt.plusSeconds(10 * 60 * 60)))

    @Test fun rituals_modern_en() =
        shoot(
            "Home_Rituals",
            FloveDevice.Modern,
            FloveLocale.En,
            home(noRating, partnerTired),
        )

    @Test fun rituals_small_de() =
        shoot(
            "Home_Rituals",
            FloveDevice.Small,
            FloveLocale.De,
            home(noRating, partnerTired),
        )

    @Test fun feelingMissYou_small_de() =
        shoot(
            "Home_FeelingMissYou",
            FloveDevice.Small,
            FloveLocale.De,
            home(noRating, FeelingsState(partner = Feeling("miss_you", moodAt, moodAt.plusSeconds(10 * 60 * 60)))),
        )

    @Test fun ritualsNothingYet_small_de() =
        shoot(
            "Home_RitualsNothingYet",
            FloveDevice.Small,
            FloveLocale.De,
            home(noRating),
        )
}
