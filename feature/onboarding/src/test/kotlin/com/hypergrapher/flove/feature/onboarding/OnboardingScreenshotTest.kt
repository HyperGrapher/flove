package com.hypergrapher.flove.feature.onboarding

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import com.hypergrapher.flove.feature.pairing.InviteUi
import com.hypergrapher.flove.feature.pairing.PairingActions
import com.hypergrapher.flove.feature.pairing.PairingContent
import com.hypergrapher.flove.feature.pairing.PairingUiState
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
class OnboardingScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val none = OnboardingActions()
    private val today = LocalDate.of(2026, 12, 16)
    private val base = OnboardingUiState(loaded = true, name = "Ada", today = today)

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        content: @Composable () -> Unit,
    ) = rule.captureScreen(name, device, locale, content = content)

    // Step 1: name
    @Test fun name_modern_en() = shoot("Onboarding_Name", FloveDevice.Modern, FloveLocale.En) { NameStep(base, none) }

    @Test fun name_small_de() = shoot("Onboarding_Name", FloveDevice.Small, FloveLocale.De) { NameStep(base, none) }

    @Test fun nameEmpty_modern_en() =
        shoot("Onboarding_NameEmpty", FloveDevice.Modern, FloveLocale.En) {
            NameStep(base.copy(name = "", nameProblem = NameProblem.Empty), none)
        }

    // Step 2: photo
    @Test fun photo_modern_en() =
        shoot(
            "Onboarding_Photo",
            FloveDevice.Modern,
            FloveLocale.En,
        ) { PhotoStep(base, none) }

    @Test fun photo_small_de() = shoot("Onboarding_Photo", FloveDevice.Small, FloveLocale.De) { PhotoStep(base, none) }

    @Test fun photoUnreadable_modern_en() =
        shoot("Onboarding_PhotoUnreadable", FloveDevice.Modern, FloveLocale.En) {
            PhotoStep(base.copy(photoUnreadable = true), none)
        }

    // Step 3: start date
    @Test fun date_modern_en() = shoot("Onboarding_Date", FloveDevice.Modern, FloveLocale.En) { DateStep(base, none) }

    @Test fun dateChosen_modern_en() =
        shoot("Onboarding_DateChosen", FloveDevice.Modern, FloveLocale.En) {
            DateStep(base.copy(startDate = today.minusDays(412)), none)
        }

    @Test fun dateChosen_small_de() =
        shoot("Onboarding_DateChosen", FloveDevice.Small, FloveLocale.De) {
            DateStep(base.copy(startDate = today.minusDays(412)), none)
        }

    @Test fun datePicker_modern_en() =
        shoot("Onboarding_DatePicker", FloveDevice.Modern, FloveLocale.En) { DateStep(base, none, pickerOpen = true) }

    // Step 4: pair (the pane of the pairing screen, without its view model)
    private val samplePane: @Composable (Modifier) -> Unit = { modifier ->
        androidx.compose.foundation.layout.Box(
            modifier
                .verticalScroll(rememberScrollState())
                .padding(top = FloveTheme.spacing.s2),
        ) {
            PairingContent(PairingUiState(invite = InviteUi.Ready("F4K9Q2", hoursLeft = 23)), PairingActions())
        }
    }

    @Test fun pair_modern_en() =
        shoot("Onboarding_Pair", FloveDevice.Modern, FloveLocale.En) {
            PairStep(none, pane = samplePane)
        }

    @Test fun pair_small_de() =
        shoot("Onboarding_Pair", FloveDevice.Small, FloveLocale.De) {
            PairStep(none, pane = samplePane)
        }
}
