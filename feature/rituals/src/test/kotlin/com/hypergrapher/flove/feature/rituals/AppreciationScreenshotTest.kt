package com.hypergrapher.flove.feature.rituals

import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Review M09 M6: the appreciation sheet, stateless, in every state the plan names. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AppreciationScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: AppreciationUi,
        text: String = "",
    ) = rule.captureScreen(name, device, locale) {
        AppreciationSheetContent(
            state = state,
            text = text,
            onText = {},
            onSend = {},
            onDismiss = {},
            onOpenPremium = {},
        )
    }

    private val ui = AppreciationUi(partnerName = "Deniz")
    private val typed = "Thank you for making coffee before my early meeting. Tiny thing, huge day."

    @Test fun empty_modern_en() = shoot("Appreciation_Empty", FloveDevice.Modern, FloveLocale.En, ui)

    @Test fun empty_small_de() = shoot("Appreciation_Empty", FloveDevice.Small, FloveLocale.De, ui)

    @Test fun typed_modern_en() = shoot("Appreciation_Typed", FloveDevice.Modern, FloveLocale.En, ui, typed)

    @Test fun typed_small_de() = shoot("Appreciation_Typed", FloveDevice.Small, FloveLocale.De, ui, typed)

    @Test fun error_modern_en() =
        shoot(
            "Appreciation_Error",
            FloveDevice.Modern,
            FloveLocale.En,
            ui.copy(result = AppreciationResult.Failed),
            typed,
        )

    @Test fun error_small_de() =
        shoot(
            "Appreciation_Error",
            FloveDevice.Small,
            FloveLocale.De,
            ui.copy(result = AppreciationResult.Failed),
            typed,
        )

    @Test fun limit_modern_en() =
        shoot(
            "Appreciation_Limit",
            FloveDevice.Modern,
            FloveLocale.En,
            ui.copy(result = AppreciationResult.LimitReached),
        )

    @Test fun limit_small_de() =
        shoot(
            "Appreciation_Limit",
            FloveDevice.Small,
            FloveLocale.De,
            ui.copy(result = AppreciationResult.LimitReached),
        )
}
