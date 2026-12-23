package com.hypergrapher.flove.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.hypergrapher.flove.core.designsystem.FloveTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Review M17 L2: the goodbye page is all there is while it shows. */
@RunWith(RobolectricTestRunner::class)
class FarewellTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun l2_tapsAndScreenReadersDoNotReachWhatLiesBelow() {
        var pending by mutableStateOf(true)
        var taps = 0
        rule.setContent {
            FloveTheme {
                Box(Modifier.fillMaxSize()) {
                    FarewellHost(pending, onClose = { pending = false }) {
                        Box(Modifier.fillMaxSize().clickable { taps++ }) { Text("Below") }
                    }
                }
            }
        }
        rule.onNodeWithText("Below").assertDoesNotExist()
        // the empty corner of the page
        rule.onRoot().performTouchInput {
            down(Offset(2f, 2f))
            up()
        }
        rule.waitForIdle()
        assertEquals(0, taps)

        pending = false
        rule.waitForIdle()
        rule.onNodeWithText("Below").assertExists()
        rule.onRoot().performTouchInput {
            down(Offset(2f, 2f))
            up()
        }
        rule.waitForIdle()
        assertEquals(1, taps)
    }
}
