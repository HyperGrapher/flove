package com.hypergrapher.flove.feature.rituals

import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.model.rituals.Feeling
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
import java.time.ZoneId

/** Review M09 2026-12-19: the feeling sheet, empty and with my current feeling ("until 03:00", Stop sharing). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class FeelingScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val shared = Instant.parse("2026-12-18T13:20:00Z")
    private val mine = Feeling("tired", shared, Instant.parse("2026-12-19T02:00:00Z"))

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: FeelingUi,
    ) = rule.captureScreen(name, device, locale) {
        FeelingSheetContent(
            state = state,
            onSelect = {},
            onStop = {},
            onDismiss = {},
            zone = ZoneId.of("UTC"),
        )
    }

    @Test fun empty_modern_en() = shoot("Feeling_Empty", FloveDevice.Modern, FloveLocale.En, FeelingUi("Deniz"))

    @Test fun empty_small_de() = shoot("Feeling_Empty", FloveDevice.Small, FloveLocale.De, FeelingUi("Deniz"))

    @Test fun sharing_modern_en() =
        shoot("Feeling_Sharing", FloveDevice.Modern, FloveLocale.En, FeelingUi("Deniz", mine = mine))

    @Test fun sharing_small_de() =
        shoot("Feeling_Sharing", FloveDevice.Small, FloveLocale.De, FeelingUi("Deniz", mine = mine))

    @Test fun error_small_de() =
        shoot(
            "Feeling_Error",
            FloveDevice.Small,
            FloveLocale.De,
            FeelingUi("Deniz", failed = true),
        )
}
