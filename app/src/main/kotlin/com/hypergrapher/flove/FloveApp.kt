package com.hypergrapher.flove

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.hypergrapher.flove.core.model.nav.PremiumKey
import com.hypergrapher.flove.core.model.nav.QuestionHistoryKey
import com.hypergrapher.flove.core.model.nav.QuestionsKey
import com.hypergrapher.flove.core.model.nav.RevealKey
import com.hypergrapher.flove.core.model.nav.TopLevelKeys
import com.hypergrapher.flove.core.ui.DevToolsEntry
import com.hypergrapher.flove.feature.auth.AuthFlow
import com.hypergrapher.flove.feature.explore.exploreEntry
import com.hypergrapher.flove.feature.feed.feedEntry
import com.hypergrapher.flove.feature.home.homeEntry
import com.hypergrapher.flove.feature.memories.memoriesEntry
import com.hypergrapher.flove.feature.onboarding.OnboardingRoute
import com.hypergrapher.flove.feature.pairing.PairingRoute
import com.hypergrapher.flove.feature.premium.premiumEntry
import com.hypergrapher.flove.feature.questions.questionsEntries
import com.hypergrapher.flove.feature.us.usEntry
import com.hypergrapher.flove.shell.MainShell
import com.hypergrapher.flove.shell.TabNavigator
import com.hypergrapher.flove.start.AppStartState
import com.hypergrapher.flove.start.AppStartViewModel
import com.hypergrapher.flove.start.BackendNotConfiguredScreen
import com.hypergrapher.flove.start.LoadFailedScreen

/** Root of the app UI: sign-in, set-up and pairing, then the five tabs. */
@Composable
fun FloveApp(
    startViewModel: AppStartViewModel,
    devTools: Set<DevToolsEntry> = emptySet(),
) {
    val start by startViewModel.state.collectAsStateWithLifecycle()
    val sessionKey by startViewModel.sessionKey.collectAsStateWithLifecycle()
    val activity = LocalActivity.current as ComponentActivity
    // The phone's language or time zone may have changed while the app was in the background (review H1).
    LifecycleEventEffect(Lifecycle.Event.ON_START) { startViewModel.onAppStart() }
    SessionScope(sessionKey, activity) {
        Box(Modifier.fillMaxSize()) {
            AppRoute(start, startViewModel)
            // Dev builds only: the Dev button and the Test partner screen (docs/plan/M04a-solo-testing.md).
            if (start !is AppStartState.Loading) devTools.forEach { it.Overlay() }
        }
    }
}

@Composable
private fun AppRoute(
    start: AppStartState,
    startViewModel: AppStartViewModel,
) {
    when (val route = start) {
        AppStartState.Loading -> {
            Unit
        }

        // the splash screen is still showing
        is AppStartState.NotConfigured -> {
            BackendNotConfiguredScreen(route.missing)
        }

        AppStartState.SignedOut -> {
            AuthFlow()
        }

        AppStartState.LoadFailed -> {
            LoadFailedScreen(
                onRetry = startViewModel::refreshNow,
                onSignOut = startViewModel::signOut,
            )
        }

        AppStartState.Onboarding -> {
            OnboardingRoute()
        }

        AppStartState.Pairing -> {
            PairingRoute()
        }

        AppStartState.Main -> {
            MainTabs()
        }
    }
}

/** Five tab back stacks in a Navigation 3 host, under the floating tab bar. */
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
                    homeEntry(
                        onOpenQuestions = { navigator.push(QuestionsKey) },
                        onOpenPremium = { navigator.push(PremiumKey()) },
                    )
                    questionsEntries(
                        onBack = { navigator.back() },
                        onOpenReveal = { itemId -> navigator.push(RevealKey(itemId)) },
                        onOpenHistory = { navigator.push(QuestionHistoryKey) },
                        onOpenPremium = { feature -> navigator.push(PremiumKey(feature.id)) },
                    )
                    premiumEntry(onBack = { navigator.back() })
                    exploreEntry()
                    feedEntry()
                    memoriesEntry()
                    usEntry()
                },
        )
    }
}
