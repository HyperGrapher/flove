package com.hypergrapher.flove.shell

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.hypergrapher.flove.core.model.nav.ExploreKey
import com.hypergrapher.flove.core.model.nav.HomeKey
import com.hypergrapher.flove.core.model.nav.TopLevelKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Review M12: the shell swaps one back stack per tab inside a single NavDisplay. A tab's view models (and with
 * them Home's refresh loop and the scroll state) must survive a trip to another tab and back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TabSwitchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    class TabViewModel : ViewModel() {
        var cleared = false

        override fun onCleared() {
            cleared = true
        }
    }

    @Test
    fun aTabKeepsItsViewModelWhileAnotherTabIsOpen() {
        val seen = mutableMapOf<String, TabViewModel>()
        val index = mutableIntStateOf(0)
        val stacks = TopLevelKeys.map { mutableListOf<NavKey>(it) }
        rule.setContent {
            val navigator = remember { TabNavigator(TopLevelKeys, stacks, index) }
            NavDisplay(
                backStack = navigator.displayStack,
                entryDecorators =
                    listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                    ),
                entryProvider =
                    entryProvider {
                        entry<HomeKey> {
                            seen["home"] = viewModel<TabViewModel>()
                            Text("home")
                        }
                        entry<ExploreKey> {
                            seen["explore"] = viewModel<TabViewModel>()
                            Text("explore")
                        }
                        entry<com.hypergrapher.flove.core.model.nav.FeedKey> { Text("feed") }
                        entry<com.hypergrapher.flove.core.model.nav.MemoriesKey> { Text("memories") }
                        entry<com.hypergrapher.flove.core.model.nav.UsKey> { Text("us") }
                    },
            )
        }
        val home = seen.getValue("home")
        index.intValue = 1
        rule.waitForIdle()
        assertFalse("Home's view model was cleared by switching tabs", home.cleared)
        index.intValue = 0
        rule.waitForIdle()
        assertEquals("Home keeps the same view model after coming back", home, seen["home"])
    }
}
