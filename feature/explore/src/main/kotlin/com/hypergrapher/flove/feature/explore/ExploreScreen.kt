package com.hypergrapher.flove.feature.explore

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.model.nav.ExploreKey
import com.hypergrapher.flove.core.ui.PlaceholderScreen

@Composable
fun ExploreScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = stringResource(R.string.explore_coming_soon),
        message = stringResource(R.string.explore_coming_soon_hint),
        modifier = modifier,
    )
}

/** Registers this tab's root destination with the app's Navigation 3 host. */
fun EntryProviderScope<NavKey>.exploreEntry() {
    entry<ExploreKey> { ExploreScreen() }
}
