package com.hypergrapher.flove

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.hypergrapher.flove.core.model.nav.TopLevelKeys
import com.hypergrapher.flove.feature.auth.AuthFlow
import com.hypergrapher.flove.feature.auth.OnboardingSoonRoute
import com.hypergrapher.flove.feature.explore.exploreEntry
import com.hypergrapher.flove.feature.feed.feedEntry
import com.hypergrapher.flove.feature.home.homeEntry
import com.hypergrapher.flove.feature.memories.memoriesEntry
import com.hypergrapher.flove.feature.us.usEntry
import com.hypergrapher.flove.shell.MainShell
import com.hypergrapher.flove.shell.TabNavigator
import com.hypergrapher.flove.start.AppStartState
import com.hypergrapher.flove.start.AppStartViewModel
import com.hypergrapher.flove.start.BackendNotConfiguredScreen

/** Root of the app UI: chooses the start route, then the five tabs once signed in. */
@Composable
fun FloveApp(startViewModel: AppStartViewModel) {
    val start by startViewModel.state.collectAsStateWithLifecycle()
    when (val route = start) {
        AppStartState.Loading -> Unit

        // the splash screen is still showing
        is AppStartState.NotConfigured -> BackendNotConfiguredScreen(route.missing)

        AppStartState.SignedOut -> AuthFlow()

        // Until M04 adds onboarding and pairing, a signed-in user sees a placeholder with a sign-out button.
        is AppStartState.SignedIn -> OnboardingSoonRoute()
    }
}

/** Five tab back stacks in a Navigation 3 host, under the floating tab bar. Shown again once M04 adds pairing. */
@Composable
internal fun MainTabs() {
    val stacks = TopLevelKeys.map { key -> rememberNavBackStack(key) }
    val currentIndex = rememberSaveable { mutableIntStateOf(0) }
    val navigator =
        remember(stacks, currentIndex) {
            @Suppress("UNCHECKED_CAST")
            TabNavigator(TopLevelKeys, stacks as List<MutableList<NavKey>>, currentIndex)
        }

    // At a tab root other than Home, Back goes to Home. At Home the handler is off and the system closes the app.
    BackHandler(enabled = navigator.canHandleBack && navigator.currentStack.size == 1) { navigator.back() }

    MainShell(selectedIndex = navigator.selectedIndex, onTabSelected = navigator::select) {
        NavDisplay(
            backStack = navigator.currentStack,
            onBack = { navigator.back() },
            entryDecorators =
                listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
            entryProvider =
                entryProvider {
                    homeEntry()
                    exploreEntry()
                    feedEntry()
                    memoriesEntry()
                    usEntry()
                },
        )
    }
}
