package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.PremiumState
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
class DevToolsScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val off = DevToolsUiState(backendHost = "abcdefghijklmnop.supabase.co")
    private val on = off.copy(premium = PremiumState(true, PremiumSource.Test, null))
    private val info = AppInfo("0.6.0 (6)", "debug", "com.hypergrapher.flove", 35, "abcdefghijklmnop.supabase.co", false)
    private val log =
        listOf(
            "2026-12-18T10:00:00Z I/sync couple changed",
            "2026-12-18T10:00:01Z I/sync event premium_changed",
            "2026-12-18T10:00:02Z I/premium set_test_premium true -> ok",
            "2026-12-18T10:00:03Z W/realtime channel closed, retrying",
        )

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) = rule.captureScreen(name, device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { content() }
    }

    @Test fun off_modern_en() = shoot("DevTools_Off", FloveDevice.Modern, FloveLocale.En) { DevToolsContent(off, DevToolsActions()) }

    @Test fun on_small_de() = shoot("DevTools_On", FloveDevice.Small, FloveLocale.De) { DevToolsContent(on, DevToolsActions()) }

    @Test fun appInfo_small_de() = shoot("DevTools_AppInfo", FloveDevice.Small, FloveLocale.De) { AppInfoContent(info, onBack = {}) }

    @Test fun logs_small_de() = shoot("DevTools_Logs", FloveDevice.Small, FloveLocale.De) { LogsContent(log, {}, {}, {}) }
}
