package com.hypergrapher.flove.feature.premium

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.PremiumState
import com.hypergrapher.flove.core.premium.PremiumFeature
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PremiumScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val free = PremiumUiState(partnerName = "Deniz")
    private val active =
        PremiumUiState(PremiumState(true, PremiumSource.Test, null), partnerName = "Deniz", isTester = true)

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: PremiumUiState,
        highlight: PremiumFeature? = null,
    ) = rule.captureScreen(name, device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
            PremiumContent(state, PremiumActions(), highlight = highlight)
        }
    }

    @Test fun free_modern_en() = shoot("Premium_Free", FloveDevice.Modern, FloveLocale.En, free)

    @Test fun free_small_de() =
        shoot("Premium_Free", FloveDevice.Small, FloveLocale.De, free.copy(isTester = true), PremiumFeature.Letters)

    @Test fun active_modern_en() = shoot("Premium_Active", FloveDevice.Modern, FloveLocale.En, active)

    @Test fun active_small_de() = shoot("Premium_Active", FloveDevice.Small, FloveLocale.De, active)

    @Test fun play_small_de() =
        shoot(
            "Premium_ActivePlay",
            FloveDevice.Small,
            FloveLocale.De,
            PremiumUiState(PremiumState(true, PremiumSource.Play, Instant.parse("2027-06-01T00:00:00Z")), "Deniz"),
        )
}
