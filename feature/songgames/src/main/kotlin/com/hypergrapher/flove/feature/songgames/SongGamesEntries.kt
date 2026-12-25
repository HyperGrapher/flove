package com.hypergrapher.flove.feature.songgames

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.model.nav.ClipKey
import com.hypergrapher.flove.core.model.nav.ClipsKey
import com.hypergrapher.flove.core.model.nav.GuessKey
import com.hypergrapher.flove.core.model.nav.HumKey
import com.hypergrapher.flove.core.model.nav.HumRecordKey
import com.hypergrapher.flove.core.model.nav.WhoKey
import com.hypergrapher.flove.core.model.nav.WhoRoundKey

/** Where the song games lead. */
data class SongGameRoutes(
    val onBack: () -> Unit = {},
    val onRecord: (title: String?, artist: String?) -> Unit = { _, _ -> },
    /** After a hum was handed over: back to "Hum it", which shows it on its way. */
    val onSent: () -> Unit = {},
    val onRound: (roundId: String) -> Unit = {},
    val onPremium: () -> Unit = {},
    /** Pick a song and its seconds, and back to "Guess the song" once it is sent (M21E). */
    val onClip: () -> Unit = {},
    val onClipSent: () -> Unit = {},
    val onWho: () -> Unit = {},
    val onWhoRound: (roundId: String) -> Unit = {},
    val onAddSong: () -> Unit = {},
)

/** Hum it (M21D), Guess the song and Who sent it? (M21E). */
fun EntryProviderScope<NavKey>.songGamesEntries(routes: SongGameRoutes) {
    entry<HumKey> { HumRoute(routes) }
    entry<HumRecordKey> { key -> HumRecordRoute(key.title, key.artist, routes) }
    entry<GuessKey> { key -> GuessRoute(key.roundId, routes) }
    entry<ClipsKey> { ClipsRoute(routes) }
    entry<ClipKey> { ClipRoute(routes) }
    entry<WhoKey> { WhoRoute(routes) }
    entry<WhoRoundKey> { key -> WhoRoundRoute(key.roundId, routes) }
}
