package com.hypergrapher.flove.feature.pairing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.FloveSheetSurface
import com.hypergrapher.flove.core.designsystem.FloveTheme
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
class PairingScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val ready = PairingUiState(invite = InviteUi.Ready("F4K9Q2", hoursLeft = 23))

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: PairingUiState,
    ) = rule.captureScreen(name, device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
            Box(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = FloveTheme.spacing.screen)
                    .padding(top = FloveTheme.spacing.s6),
            ) { PairingContent(state, PairingActions()) }
        }
    }

    private fun sheet(
        device: FloveDevice,
        locale: FloveLocale,
    ) = rule.captureScreen("Pairing_Preview", device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg), contentAlignment = Alignment.BottomCenter) {
            FloveSheetSurface {
                PairPreviewContent(PreviewUi("Deniz", null), accepting = false, onAccept = {}, onDismiss = {})
            }
        }
    }

    @Test fun mine_modern_en() = shoot("Pairing_MyCode", FloveDevice.Modern, FloveLocale.En, ready)

    @Test fun mine_small_de() = shoot("Pairing_MyCode", FloveDevice.Small, FloveLocale.De, ready)

    @Test fun entering_modern_en() =
        shoot(
            "Pairing_Entering",
            FloveDevice.Modern,
            FloveLocale.En,
            ready.copy(entered = "M7"),
        )

    @Test fun entering_small_de() =
        shoot(
            "Pairing_Entering",
            FloveDevice.Small,
            FloveLocale.De,
            ready.copy(entered = "M7"),
        )

    @Test fun lookingUp_modern_en() =
        shoot("Pairing_LookingUp", FloveDevice.Modern, FloveLocale.En, ready.copy(entered = "F4K9Q2", lookingUp = true))

    @Test fun loading_modern_en() =
        shoot(
            "Pairing_Loading",
            FloveDevice.Modern,
            FloveLocale.En,
            PairingUiState(entered = ""),
        )

    @Test fun codeFailed_modern_en() =
        shoot(
            "Pairing_CodeFailed",
            FloveDevice.Modern,
            FloveLocale.En,
            PairingUiState(invite = InviteUi.Failed(FloveError.Network)),
        )

    @Test fun invalid_modern_en() =
        shoot(
            "Pairing_Invalid",
            FloveDevice.Modern,
            FloveLocale.En,
            ready.copy(entered = "ZZZZZZ", entryError = FloveError.InviteInvalid),
        )

    @Test fun expired_modern_en() =
        shoot(
            "Pairing_Expired",
            FloveDevice.Modern,
            FloveLocale.En,
            ready.copy(entered = "F4K9Q2", entryError = FloveError.InviteExpired),
        )

    @Test fun expired_small_de() =
        shoot(
            "Pairing_Expired",
            FloveDevice.Small,
            FloveLocale.De,
            ready.copy(entered = "F4K9Q2", entryError = FloveError.InviteExpired),
        )

    @Test fun used_modern_en() =
        shoot(
            "Pairing_Used",
            FloveDevice.Modern,
            FloveLocale.En,
            ready.copy(entered = "F4K9Q2", entryError = FloveError.InviteUsed),
        )

    @Test fun own_modern_en() =
        shoot(
            "Pairing_Own",
            FloveDevice.Modern,
            FloveLocale.En,
            ready.copy(entered = "F4K9Q2", entryError = FloveError.OwnInvite),
        )

    @Test fun alreadyPaired_modern_en() =
        shoot(
            "Pairing_AlreadyPaired",
            FloveDevice.Modern,
            FloveLocale.En,
            ready.copy(entered = "F4K9Q2", entryError = FloveError.AlreadyPaired),
        )

    @Test fun tooMany_small_de() =
        shoot(
            "Pairing_TooMany",
            FloveDevice.Small,
            FloveLocale.De,
            ready.copy(entered = "F4K9Q2", entryError = FloveError.TooManyRequests),
        )

    @Test fun preview_modern_en() = sheet(FloveDevice.Modern, FloveLocale.En)

    @Test fun preview_small_de() = sheet(FloveDevice.Small, FloveLocale.De)
}
