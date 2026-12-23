package com.hypergrapher.flove.feature.settings

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.model.nav.CoupleSettingsKey
import com.hypergrapher.flove.core.model.nav.DeleteAccountKey
import com.hypergrapher.flove.core.model.nav.ExportKey
import com.hypergrapher.flove.core.model.nav.HiddenEventsKey
import com.hypergrapher.flove.core.model.nav.LegalKey
import com.hypergrapher.flove.core.model.nav.LicencesKey
import com.hypergrapher.flove.core.model.nav.NotificationSettingsKey
import com.hypergrapher.flove.core.model.nav.ProfileEditKey
import com.hypergrapher.flove.core.model.nav.SettingsKey
import com.hypergrapher.flove.core.model.nav.UnpairKey

/** Settings and every page under it. */
fun EntryProviderScope<NavKey>.settingsEntries(
    onBack: () -> Unit,
    onOpen: (NavKey) -> Unit,
) {
    entry<SettingsKey> { SettingsScreen(onBack, onOpen) }
    entry<NotificationSettingsKey> { NotificationSettingsScreen(onBack) }
    entry<ProfileEditKey> { ProfileEditScreen(onBack) }
    entry<CoupleSettingsKey> { CoupleSettingsScreen(onBack) }
    entry<HiddenEventsKey> { HiddenEventsScreen(onBack) }
    entry<ExportKey> { ExportScreen(onBack) }
    entry<UnpairKey> { UnpairScreen(onBack, onExport = { onOpen(ExportKey) }) }
    entry<DeleteAccountKey> { DeleteAccountScreen(onBack, onExport = { onOpen(ExportKey) }) }
    entry<LegalKey> { LegalScreen(onBack) }
    entry<LicencesKey> { LicencesScreen(onBack) }
}
