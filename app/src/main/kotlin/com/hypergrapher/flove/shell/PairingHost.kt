package com.hypergrapher.flove.shell

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.hypergrapher.flove.core.model.nav.SettingsKey
import com.hypergrapher.flove.feature.music.SongPlayerHost
import com.hypergrapher.flove.feature.music.musicSettingsEntry
import com.hypergrapher.flove.feature.onboarding.OnboardingRoute
import com.hypergrapher.flove.feature.pairing.PairingRoute
import com.hypergrapher.flove.feature.settings.settingsEntries
import com.hypergrapher.flove.widget.widgetsEntry
import kotlinx.serialization.Serializable

@Serializable
internal data object PairingHomeKey : NavKey

/**
 * Pairing with Settings behind it: without a partner there are no tabs, and people must still reach their account
 * (export, sign out, delete) from there (M17).
 */
@Composable
fun PairingHost() = WithSettingsBehind { openSettings -> PairingRoute(onOpenSettings = openSettings) }

/** Set-up the same way: somebody who never paired stays on its last step (review H1, D-340). */
@Composable
fun OnboardingHost() = WithSettingsBehind { openSettings -> OnboardingRoute(onOpenSettings = openSettings) }

/** [home] with Settings and its pages on top of it; Back returns to where it was. */
@Composable
private fun WithSettingsBehind(home: @Composable (openSettings: () -> Unit) -> Unit) {
    val stack = rememberNavBackStack(PairingHomeKey)

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
    SongPlayerHost {
        NavDisplay(
            backStack = stack,
            onBack = ::back,
            entryDecorators =
                listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
            entryProvider =
                entryProvider {
                    entry<PairingHomeKey> { home { stack.add(SettingsKey) } }
                    settingsEntries(onBack = ::back, onOpen = { stack.add(it) })
                    widgetsEntry(onBack = ::back)
                    musicSettingsEntry(onBack = ::back)
                },
        )
    }
}
