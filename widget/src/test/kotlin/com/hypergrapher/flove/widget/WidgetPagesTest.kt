package com.hypergrapher.flove.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.widget.WidgetBoard
import com.hypergrapher.flove.core.model.widget.WidgetStyle
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** The style picker and the Widgets page in Settings. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WidgetPagesTest {
    @get:Rule
    val compose = createComposeRule()

    private val before = TimeZone.getDefault()

    @Before
    fun berlin() = TimeZone.setDefault(TimeZone.getTimeZone(Boards.zone))

    @After
    fun back() = TimeZone.setDefault(before)

    private val free = Boards.together.copy(premium = false)

    @Composable
    private fun Picker(
        kind: WidgetKind,
        board: WidgetBoard.Together,
        style: WidgetStyle,
        onUse: (WidgetStyle) -> Unit = {},
        onPremium: () -> Unit = {},
    ) = StylePicker(kind, board, style, onUse, onPremium, onClose = {})

    @Test
    fun pickerModern() =
        compose.captureScreen("Widgets_Picker") { Picker(WidgetKind.Days, Boards.together, WidgetStyle.Warm) }

    @Test
    fun pickerLockedSmall() =
        compose.captureScreen("Widgets_PickerLocked", FloveDevice.Small, FloveLocale.De) {
            Picker(WidgetKind.Feeling, free, WidgetStyle.Glass)
        }

    private val state =
        WidgetsUiState(
            Boards.together,
            mapOf(WidgetKind.Days to listOf(PlacedWidget(1, WidgetStyle.Glass))),
            canAdd = true,
        )

    @Test
    fun pageModern() = compose.captureScreen("Widgets_Page") { WidgetsContent(state, {}, {}, {}) }

    @Test
    fun pageSmall() =
        compose.captureScreen("Widgets_Page", FloveDevice.Small, FloveLocale.De) { WidgetsContent(state, {}, {}, {}) }

    @Test
    fun pageEndSmall() =
        compose.captureScreen("Widgets_Page", FloveDevice.Small, FloveLocale.De, scrollToEnd = true) {
            WidgetsContent(state.copy(canAdd = false), {}, {}, {})
        }

    @Test
    fun `a locked style leads to Premium and is never used`() {
        val used = mutableListOf<WidgetStyle>()
        var premium = 0
        compose.setContent {
            FloveTheme { Picker(WidgetKind.Days, free, WidgetStyle.Love, { used += it }, { premium++ }) }
        }
        compose.onNodeWithContentDescription("Warm. Part of Flove Premium").performClick()
        compose.onNodeWithText("See Flove Premium").performClick()
        assertEquals(1, premium)
        compose.onNodeWithText("Love").performClick()
        compose.onNodeWithText("Use this style").performClick()
        assertEquals(listOf(WidgetStyle.Love), used)
    }

    @Test
    fun `with Premium every style can be used`() {
        val used = mutableListOf<WidgetStyle>()
        compose.setContent { FloveTheme { Picker(WidgetKind.Days, Boards.together, WidgetStyle.Love, { used += it }) } }
        compose.onNodeWithText("Glass").performClick()
        compose.onNodeWithText("Your wallpaper shines through").assertExists()
        compose.onNodeWithText("Use this style").performClick()
        assertEquals(listOf(WidgetStyle.Glass), used)
    }
}
