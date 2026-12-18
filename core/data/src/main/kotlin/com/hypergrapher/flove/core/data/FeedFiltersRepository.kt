package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.datastore.UserPreferences
import com.hypergrapher.flove.core.model.feed.FeedFilterCodec
import com.hypergrapher.flove.core.model.feed.FeedFilters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** The feed's filters, kept per user so they survive a restart (docs/design/05-feed.md §3). */
@Singleton
class FeedFiltersRepository
    @Inject
    constructor(
        private val preferences: UserPreferences,
    ) {
        val filters: Flow<FeedFilters> = preferences.feedFilters.map { FeedFilterCodec.decode(it) }

        suspend fun save(filters: FeedFilters) {
            preferences.setFeedFilters(FeedFilterCodec.encode(filters))
        }
    }
