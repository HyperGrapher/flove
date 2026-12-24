package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.DevPartnerStatus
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
class TestPartnerScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val none = TestPartnerUiState(isTester = true, status = DevPartnerStatus(false, false, emptyList()))
    private val paired = TestPartnerUiState(isTester = true, status = DevPartnerStatus(true, true, emptyList()))

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: TestPartnerUiState,
    ) = rule.captureScreen(name, device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { TestPartnerContent(state, TestPartnerActions()) }
    }

    @Test fun none_modern_en() = shoot("TestPartner_None", FloveDevice.Modern, FloveLocale.En, none)

    @Test fun none_small_de() = shoot("TestPartner_None", FloveDevice.Small, FloveLocale.De, none)

    @Test fun checking_modern_en() = shoot("TestPartner_Checking", FloveDevice.Modern, FloveLocale.En, TestPartnerUiState(isTester = true))

    private val offline = TestPartnerUiState(isTester = true, unavailable = FloveError.Network)
    private val refused = TestPartnerUiState(isTester = true, unavailable = FloveError.Forbidden)

    @Test fun offline_modern_en() = shoot("TestPartner_Offline", FloveDevice.Modern, FloveLocale.En, offline)

    @Test fun offline_small_de() = shoot("TestPartner_Offline", FloveDevice.Small, FloveLocale.De, offline)

    @Test fun refused_modern_en() = shoot("TestPartner_Refused", FloveDevice.Modern, FloveLocale.En, refused)

    @Test fun refused_small_de() = shoot("TestPartner_Refused", FloveDevice.Small, FloveLocale.De, refused)

    @Test fun paired_modern_en() = shoot("TestPartner_Paired", FloveDevice.Modern, FloveLocale.En, paired)

    @Test fun paired_small_de() = shoot("TestPartner_Paired", FloveDevice.Small, FloveLocale.De, paired)

    @Test fun real_partner_small_de() =
        shoot(
            "TestPartner_RealPartner",
            FloveDevice.Small,
            FloveLocale.De,
            paired.copy(status = DevPartnerStatus(exists = true, paired = true, pending = emptyList(), real = true)),
        )

    @Test fun result_modern_en() =
        shoot(
            "TestPartner_Result",
            FloveDevice.Modern,
            FloveLocale.En,
            paired.copy(
                status = DevPartnerStatus(true, true, listOf("answer_daily", "respond_pending")),
                message = TestPartnerMessage.Acted("ping", "ok"),
            ),
        )

    @Test fun confirmRemove_small_de() =
        shoot(
            "TestPartner_ConfirmRemove",
            FloveDevice.Small,
            FloveLocale.De,
            // not paired, so the confirmation sits near the top and fits the small screen
            none.copy(status = DevPartnerStatus(true, false, emptyList()), confirmRemove = true),
        )

    @Test fun unpaired_modern_en() =
        shoot(
            "TestPartner_Unpaired",
            FloveDevice.Modern,
            FloveLocale.En,
            none.copy(status = DevPartnerStatus(true, false, emptyList())),
        )

    @Test fun error_small_de() =
        shoot(
            "TestPartner_Error",
            FloveDevice.Small,
            FloveLocale.De,
            none.copy(message = TestPartnerMessage.Failed(FloveError.Network)),
        )
}
