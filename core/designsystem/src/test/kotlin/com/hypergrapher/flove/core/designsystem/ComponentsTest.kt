package com.hypergrapher.flove.core.designsystem

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ComponentsTest {
    @get:Rule
    val rule = createComposeRule()

    @Test fun otpFieldFillsAllBoxesOnPaste() {
        var code by mutableStateOf("")
        rule.setContent { FloveTheme { OtpField(value = code, onValueChange = { code = it }) } }
        rule.onNode(hasSetTextAction()).performTextInput("123456")
        assertEquals("123456", code)
        "123456".forEach { rule.onAllNodesWithText(it.toString()).assertCountEquals(1) }
    }

    @Test fun otpFieldIgnoresNonDigitsAndExtraDigits() {
        var code by mutableStateOf("")
        rule.setContent { FloveTheme { OtpField(value = code, onValueChange = { code = it }) } }
        rule.onNode(hasSetTextAction()).performTextInput("12ab34567890")
        assertEquals("123456", code)
    }

    @Test fun switchToggles() {
        var on by mutableStateOf(false)
        rule.setContent { FloveTheme { FloveSwitch(checked = on, onCheckedChange = { on = it }) } }
        val node = rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        node.assertIsOff()
        node.performClick()
        node.assertIsOn()
        assertEquals(true, on)
    }

    @Test fun segmentedControlSelects() {
        var selected by mutableIntStateOf(0)
        rule.setContent {
            FloveTheme { SegmentedControl(listOf("English", "Deutsch"), selected, { selected = it }) }
        }
        rule.onNodeWithText("English").assertIsSelected()
        rule.onNodeWithText("Deutsch").performClick()
        rule.onNodeWithText("Deutsch").assertIsSelected()
        assertEquals(1, selected)
    }

    @Test fun buttonDoesNotClickWhileLoading() {
        var clicks = 0
        rule.setContent { FloveTheme { FloveButton("Go", onClick = { clicks++ }, loading = true) } }
        rule.onNode(hasClickAction()).performClick()
        assertEquals(0, clicks)
    }
}
