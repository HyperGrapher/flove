package com.hypergrapher.flove.feature.rituals

import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.model.rituals.MoodEntry
import com.hypergrapher.flove.core.model.rituals.MyRating
import com.hypergrapher.flove.core.model.rituals.PartnerRating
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
class TonightScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val day = LocalDate.of(2026, 12, 18)
    private val ratedAt = Instant.parse("2026-12-18T20:41:00Z")

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: TonightUi,
    ) = rule.captureScreen(name, device, locale) {
        TonightContent(
            state = state,
            onBack = {},
            onSelectMood = {},
            onSelectRating = {},
            onLine = {},
            onStarter = {},
            onSave = {},
        )
    }

    @Test fun empty_modern_en() =
        shoot(
            "Tonight_Empty",
            FloveDevice.Modern,
            FloveLocale.En,
            TonightUi(partnerName = "Deniz", state = TonightState(day, null, false, null, null, null, null)),
        )

    @Test fun waitingForPartner_small_de() =
        shoot(
            "Tonight_WaitingForPartner",
            FloveDevice.Small,
            FloveLocale.De,
            TonightUi(
                partnerName = "Deniz",
                state =
                    TonightState(
                        day,
                        MyRating(4, "Long walk and good talks", "calm"),
                        false,
                        null,
                        null,
                        null,
                        null,
                    ),
                mood = null,
                rating = 4,
                line = "Long walk and good talks",
            ),
        )

    @Test fun partnerRatedFirst_modern_en() =
        shoot(
            "Tonight_PartnerRatedFirst",
            FloveDevice.Modern,
            FloveLocale.En,
            TonightUi(
                partnerName = "Deniz",
                state = TonightState(day, null, true, ratedAt, null, null, MoodEntry("tired", ratedAt)),
            ),
        )

    @Test fun revealed_small_de() =
        shoot(
            "Tonight_Revealed",
            FloveDevice.Small,
            FloveLocale.De,
            TonightUi(
                partnerName = "Deniz",
                state =
                    TonightState(
                        day = day,
                        myRating = MyRating(4, "Long walk and good talks", "calm"),
                        partnerRated = true,
                        partnerRatedAt = ratedAt,
                        partnerRating = PartnerRating(3, "Tired, but happy"),
                        myMood = MoodEntry("calm", ratedAt),
                        partnerMood = MoodEntry("tired", ratedAt),
                    ),
                mood = null,
                rating = 4,
                line = "Long walk and good talks",
            ),
        )
}
