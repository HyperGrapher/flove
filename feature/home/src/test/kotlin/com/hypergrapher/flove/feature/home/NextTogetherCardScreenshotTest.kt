package com.hypergrapher.flove.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.calendar.TogetherCountdown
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

/** The Home countdown card for "Next together" (M13): minutes ahead, in both languages, on the small phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class NextTogetherCardScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        countdown: TogetherCountdown,
    ) = rule.captureScreen(name, device, locale, settleMillis = SETTLE_MILLIS) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg).padding(FloveTheme.spacing.screen)) {
            NextTogetherCard(
                state =
                    NextTogetherUiState(
                        next =
                            NextTogether(
                                eventId = "dinner",
                                title = "Dinner",
                                kind = EventKind.Date,
                                allDay = false,
                                startsAt = Instant.parse("2026-12-19T18:00:00Z"),
                            ),
                        countdown = countdown,
                    ),
                onClick = {},
            )
        }
    }

    @Test fun minutes_modern_en() =
        shoot("Home_NextTogether", FloveDevice.Modern, FloveLocale.En, TogetherCountdown.Minutes(15))

    @Test fun minutes_small_de() =
        shoot("Home_NextTogether", FloveDevice.Small, FloveLocale.De, TogetherCountdown.Minutes(15))

    @Test fun today_small_en() =
        shoot(
            "Home_NextTogetherToday",
            FloveDevice.Small,
            FloveLocale.En,
            TogetherCountdown.Today,
        )

    private companion object {
        const val SETTLE_MILLIS = 1500L
    }
}
