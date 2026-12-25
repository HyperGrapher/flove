package com.hypergrapher.flove.feature.songgames

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.model.nav.GuessKey
import com.hypergrapher.flove.core.model.nav.HumKey
import com.hypergrapher.flove.core.model.nav.HumRecordKey

/** Where the song games lead. */
data class SongGameRoutes(
    val onBack: () -> Unit = {},
    val onRecord: (title: String?, artist: String?) -> Unit = { _, _ -> },
    /** After a hum was handed over: back to "Hum it", which shows it on its way. */
    val onSent: () -> Unit = {},
    val onRound: (roundId: String) -> Unit = {},
    val onPremium: () -> Unit = {},
)

/** Hum it (M21D). */
fun EntryProviderScope<NavKey>.songGamesEntries(routes: SongGameRoutes) {
    entry<HumKey> { HumRoute(routes) }
    entry<HumRecordKey> { key -> HumRecordRoute(key.title, key.artist, routes) }
    entry<GuessKey> { key -> GuessRoute(key.roundId, routes) }
}
