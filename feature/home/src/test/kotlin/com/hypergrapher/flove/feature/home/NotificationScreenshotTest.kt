package com.hypergrapher.flove.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.NotificationPrefs
import com.hypergrapher.flove.core.model.TodayCardState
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
class NotificationScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val prefs =
        NotificationPrefs(
            types = mapOf("thread_message" to false),
            quietStart = 22 * 60,
            quietEnd = 7 * 60,
            ritualReminder = 21 * 60,
        )

    private fun shootSettings(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        allowed: Boolean,
    ) = rule.captureScreen(name, device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
            NotificationSettingsContent(
                state = NotificationSettingsUi(loaded = true, prefs = prefs),
                allowed = allowed,
                onBack = {},
                onSetType = { _, _ -> },
                onSetQuietHours = { _, _ -> },
                onSetRitualReminder = {},
            )
        }
    }

    @Test fun settings_modern_en() =
        shootSettings("Notifications_Settings", FloveDevice.Modern, FloveLocale.En, allowed = true)

    @Test fun settingsDenied_small_de() =
        shootSettings("Notifications_SettingsDenied", FloveDevice.Small, FloveLocale.De, allowed = false)

    @Test fun prompt_small_de() =
        rule.captureScreen("Home_NotificationPrompt", FloveDevice.Small, FloveLocale.De) {
            Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
                HomeContent(
                    HomeUiState(
                        myName = "Ada",
                        partnerName = "Deniz",
                        today = TodayCardUi(TodayCardState.Start, 0, 0, 4),
                    ),
                    showNotificationPrompt = true,
                    animate = false,
                )
            }
        }

    @Test fun prompt_modern_en() =
        rule.captureScreen("Home_NotificationPrompt", FloveDevice.Modern, FloveLocale.En) {
            Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
                HomeContent(
                    HomeUiState(
                        myName = "Ada",
                        partnerName = "Deniz",
                        today = TodayCardUi(TodayCardState.Start, 0, 0, 4),
                    ),
                    showNotificationPrompt = true,
                    animate = false,
                )
            }
        }
}
