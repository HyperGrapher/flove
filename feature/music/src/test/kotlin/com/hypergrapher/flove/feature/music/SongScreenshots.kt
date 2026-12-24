package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveSheetSurface
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** A phone in one fixed zone, and the two pictures every screen gets. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
abstract class SongScreenshots {
    @get:Rule val rule = createComposeRule()

    private val zone = TimeZone.getDefault()

    @Before fun fixZone() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    @After fun resetZone() = TimeZone.setDefault(zone)

    protected fun english(
        name: String,
        content: @Composable BoxScope.() -> Unit,
    ) = shoot(name, FloveDevice.Modern, FloveLocale.En, content)

    protected fun german(
        name: String,
        content: @Composable BoxScope.() -> Unit,
    ) = shoot(name, FloveDevice.Small, FloveLocale.De, content)

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        content: @Composable BoxScope.() -> Unit,
    ) = rule.captureScreen(name, device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg), content = content)
    }

    @Composable
    protected fun BoxScope.Sheet(content: @Composable () -> Unit) =
        FloveSheetSurface(Modifier.align(Alignment.BottomCenter), accent = ActivityType.Music.color) { content() }
}
