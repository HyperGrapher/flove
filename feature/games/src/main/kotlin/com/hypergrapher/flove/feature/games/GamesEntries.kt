package com.hypergrapher.flove.feature.games

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.model.nav.RoundIntroKey
import com.hypergrapher.flove.core.model.nav.RoundKey

/** A round's intro and the round itself (play, waiting, reveal, results, and the past round). */
fun EntryProviderScope<NavKey>.gamesEntries(routes: RoundRoutes) {
    entry<RoundIntroKey> { key -> IntroRoute(key.deck, key.live, routes) }
    entry<RoundKey> { key -> RoundRoute(key.roundId, key.promptId, routes) }
}
