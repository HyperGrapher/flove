package com.hypergrapher.flove.core.premium

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
class LimitReachedScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        kind: LimitKind,
    ) = rule.captureScreen(name, device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.surface).padding(FloveTheme.spacing.s6)) {
            LimitReachedBody(kind, onSeePremium = {}, onDismiss = {})
        }
    }

    @Test fun letters_modern_en() =
        shoot(
            "LimitReached_Letters",
            FloveDevice.Modern,
            FloveLocale.En,
            LimitKind.SealedLetters,
        )

    @Test fun appreciations_small_de() =
        shoot("LimitReached_Appreciations", FloveDevice.Small, FloveLocale.De, LimitKind.Appreciations)

    @Test fun photos_small_de() = shoot("LimitReached_Photos", FloveDevice.Small, FloveLocale.De, LimitKind.Photos)
}
