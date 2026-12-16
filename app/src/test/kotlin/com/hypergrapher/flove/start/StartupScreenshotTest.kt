package com.hypergrapher.flove.start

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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StartupScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val missing = listOf("SUPABASE_URL", "SUPABASE_PUBLISHABLE_KEY")

    @Test fun backendNotConfigured_modern_en() =
        composeRule.captureScreen("BackendNotConfigured", FloveDevice.Modern, FloveLocale.En) {
            BackendNotConfiguredScreen(missing)
        }

    @Test fun backendNotConfigured_small_de() =
        composeRule.captureScreen("BackendNotConfigured", FloveDevice.Small, FloveLocale.De) {
            BackendNotConfiguredScreen(missing)
        }

    @Test fun signInSoon_modern_en() =
        composeRule.captureScreen("SignInSoon", FloveDevice.Modern, FloveLocale.En) {
            SignInSoonScreen()
        }

    @Test fun signInSoon_small_de() =
        composeRule.captureScreen("SignInSoon", FloveDevice.Small, FloveLocale.De) {
            SignInSoonScreen()
        }
}
