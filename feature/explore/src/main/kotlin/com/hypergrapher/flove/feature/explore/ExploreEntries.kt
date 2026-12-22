package com.hypergrapher.flove.feature.explore

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.nav.ExploreKey
import com.hypergrapher.flove.core.model.nav.GameHistoryKey
import com.hypergrapher.flove.core.model.nav.GameLearnedKey
import com.hypergrapher.flove.core.model.nav.GameTypeKey

/** The Explore tab and the pages pushed from it; the rounds themselves are in `feature:games`. */
fun EntryProviderScope<NavKey>.exploreEntries(
    routes: ExploreRoutes,
    onBack: () -> Unit,
) {
    entry<ExploreKey> { ExploreRoute(routes) }
    entry<GameTypeKey> { key -> GameTypeRoute(GameType.fromKey(key.type) ?: GameType.KnowMe, routes, onBack) }
    entry<GameLearnedKey> { LearnedRoute(routes, onBack) }
    entry<GameHistoryKey> { key -> HistoryRoute(GameType.fromKey(key.type), routes, onBack) }
}
