package com.hypergrapher.flove.core.testing

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.hypergrapher.flove.core.designsystem.FloveTheme
import org.robolectric.RuntimeEnvironment

/**
 * Renders [content] inside [FloveTheme] at the given device size, language and font scale, and writes
 * `<name>_<device>_<locale>[_fs<scale>].png` to the module's `screenshots` folder (verify mode compares).
 * Call from a Robolectric test with `@GraphicsMode(GraphicsMode.Mode.NATIVE)`.
 */
fun ComposeContentTestRule.captureScreen(
    name: String,
    device: FloveDevice = FloveDevice.Modern,
    locale: FloveLocale = FloveLocale.En,
    fontScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    RuntimeEnvironment.setQualifiers("+${locale.id}-${device.qualifiers}")
    RuntimeEnvironment.setFontScale(fontScale)
    setContent { FloveTheme { content() } }
    val scale = if (fontScale == 1f) "" else "_fs${(fontScale * PERCENT).toInt()}"
    onRoot().captureRoboImage("screenshots/${name}_${device.id}_${locale.id}$scale.png")
}

private const val PERCENT = 100
