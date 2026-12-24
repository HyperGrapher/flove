package com.hypergrapher.flove.core.testing

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.github.takahirom.roborazzi.captureRoboImage
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.HeroPicture
import org.robolectric.RuntimeEnvironment

/**
 * Renders [content] inside [FloveTheme] at the given device size, language and font scale, and writes
 * `<name>_<device>_<locale>[_fs<scale>].png` to the module's `screenshots` folder (verify mode compares).
 * With [scrollToEnd] the page is scrolled to its end first and the file name gets `_end` (what lies below the fold).
 * Call from a Robolectric test with `@GraphicsMode(GraphicsMode.Mode.NATIVE)`.
 */
fun ComposeContentTestRule.captureScreen(
    name: String,
    device: FloveDevice = FloveDevice.Modern,
    locale: FloveLocale = FloveLocale.En,
    fontScale: Float = 1f,
    scrollToEnd: Boolean = false,
    systemBars: Boolean = false,
    /**
     * Time for entrances and bursts to end before the frame is taken, in the test's own clock: it costs no real time
     * (D-341). Content that comes from another thread is waited for with `waitUntil`, never with a sleep.
     */
    settleMillis: Long = 0L,
    content: @Composable () -> Unit,
) {
    RuntimeEnvironment.setQualifiers("+${locale.id}-${device.qualifiers}")
    RuntimeEnvironment.setFontScale(fontScale)
    if (systemBars) fitWindowToContent()
    // the hero picture is decoded in the background in the app; a screenshot must not depend on when that ends
    HeroPicture.load(RuntimeEnvironment.getApplication().resources)
    setContent { FloveTheme { content() } }
    if (systemBars) dispatchSystemBars()
    repeat((settleMillis / SETTLE_STEP_MS).toInt()) { waitForIdle() }
    if (scrollToEnd) scrollPageToEnd()
    val scale = if (fontScale == 1f) "" else "_fs${(fontScale * PERCENT).toInt()}"
    val end = if (scrollToEnd) "_end" else ""
    onRoot().captureRoboImage("screenshots/${name}${end}_${device.id}_${locale.id}$scale.png")
}

private const val PERCENT = 100
private const val SETTLE_STEP_MS = 50L
private const val STATUS_BAR_DP = 24
private const val NAVIGATION_BAR_DP = 48

/** Lets the content draw edge to edge, as MainActivity does, before the content is set. */
private fun ComposeContentTestRule.fitWindowToContent() {
    val activity = (this as? AndroidComposeTestRule<*, *>)?.activity as? Activity ?: return
    WindowCompat.setDecorFitsSystemWindows(activity.window, false)
}

/** Hands the compose root a 24 dp status bar and a 48 dp navigation bar (review M09 H3 (e)). */
private fun ComposeContentTestRule.dispatchSystemBars() {
    val activity = (this as? AndroidComposeTestRule<*, *>)?.activity as? Activity ?: return
    val density = activity.resources.displayMetrics.density
    val insets =
        WindowInsetsCompat
            .Builder()
            .setInsets(
                WindowInsetsCompat.Type.statusBars(),
                Insets.of(0, (STATUS_BAR_DP * density).toInt(), 0, 0),
            ).setInsets(
                WindowInsetsCompat.Type.navigationBars(),
                Insets.of(0, 0, 0, (NAVIGATION_BAR_DP * density).toInt()),
            ).build()
    runOnUiThread { ViewCompat.dispatchApplyWindowInsets(activity.window.decorView, insets) }
    waitForIdle()
}
