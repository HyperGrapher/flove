package com.hypergrapher.flove

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Review H3: another account never gets the previous account's view models (invite code, name, half-typed forms). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SessionScopeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    class CounterViewModel : ViewModel() {
        val id = ++created
        var cleared = false

        override fun onCleared() {
            cleared = true
        }

        companion object {
            var created = 0
        }
    }

    private val seen = mutableListOf<CounterViewModel>()

    private fun setContent(key: () -> String) =
        rule.setContent {
            SessionScope(key(), rule.activity) {
                val vm = viewModel<CounterViewModel>()
                if (seen.lastOrNull() !== vm) seen += vm
                Text("vm ${vm.id}")
            }
        }

    @Test
    fun sameAccountKeepsItsViewModelAndAnotherAccountGetsAFreshOne() {
        CounterViewModel.created = 0
        var key by mutableStateOf("user:ada")
        setContent { key }
        rule.onNodeWithText("vm 1").assertExists()

        rule.runOnIdle { key = "user:ada" }
        rule.onNodeWithText("vm 1").assertExists()
        assertEquals(1, seen.size)

        rule.runOnIdle { key = "user:deniz" }
        rule.onNodeWithText("vm 2").assertExists()
        assertTrue("the first account's view model is cleared", seen[0].cleared)
        assertFalse(seen[1].cleared)

        // signing back in as the first account starts from scratch too
        rule.runOnIdle { key = "user:ada" }
        rule.onNodeWithText("vm 3").assertExists()
        assertTrue(seen[1].cleared)
    }
}
