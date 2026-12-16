package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.FeedEventDao
import com.hypergrapher.flove.core.database.toEntity
import com.hypergrapher.flove.core.database.toModel
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.network.FeedDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** The change signal's local copy. M08 builds the feed screen and the "Needs you" query on top of it. */
@Singleton
class FeedRepository
    @Inject
    constructor(
        private val dao: FeedEventDao,
        private val source: FeedDataSource,
    ) {
        fun observeRecent(
            coupleId: String,
            limit: Int = FeedDataSource.FEED_PAGE_SIZE,
        ): Flow<List<FeedEvent>> = dao.observeRecent(coupleId, limit).map { rows -> rows.map { it.toModel() } }

        /** Fetches the newest page and stores it. */
        suspend fun refreshLatest(coupleId: String): Outcome<Int> =
            runCatchingFlove {
                val events = source.fetchEvents(coupleId)
                dao.upsertAll(events.map { it.toEntity() })
                events.size
            }
    }
