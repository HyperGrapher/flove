package com.hypergrapher.flove.core.model.nav

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The five tab roots. Cross-feature navigation goes through keys defined here and wired in `app`. */
@Serializable
data object HomeKey : NavKey

@Serializable
data object ExploreKey : NavKey

@Serializable
data object FeedKey : NavKey

@Serializable
data object MemoriesKey : NavKey

@Serializable
data object UsKey : NavKey

/** Tab order in the tab bar. Home is first and is where Back goes from any other tab. */
val TopLevelKeys: List<NavKey> = listOf(HomeKey, ExploreKey, FeedKey, MemoriesKey, UsKey)
