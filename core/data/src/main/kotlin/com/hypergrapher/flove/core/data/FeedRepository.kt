package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.FeedEventDao
import com.hypergrapher.flove.core.database.toEntity
import com.hypergrapher.flove.core.database.toModel
import com.hypergrapher.flove.core.model.FeedCursor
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

        /**
         * Brings the cache up to date: fetches the newest page and keeps paging backwards until a page contains an
         * event the phone already has (or [MAX_CATCH_UP_PAGES] pages), so a long gap leaves no hole (review M11).
         * A phone with an empty feed only needs the first page; older events load when the feed screen scrolls.
         */
        suspend fun refreshLatest(coupleId: String): Outcome<Int> =
            runCatchingFlove {
                val hadEvents = dao.count(coupleId) > 0
                var cursor: FeedCursor? = null
                var fetched = 0
                repeat(MAX_CATCH_UP_PAGES) {
                    val events = source.fetchEvents(coupleId, FeedDataSource.FEED_PAGE_SIZE, cursor)
                    val known = dao.countCached(events.map { it.id })
                    dao.upsertAll(events.map { it.toEntity() })
                    fetched += events.size
                    val last = events.lastOrNull() ?: return@runCatchingFlove fetched
                    val reachedCache = !hadEvents || known > 0
                    val lastPage = events.size < FeedDataSource.FEED_PAGE_SIZE
                    if (reachedCache || lastPage) return@runCatchingFlove fetched
                    cursor = FeedCursor(last.createdAt, last.id)
                }
                fetched
            }

        private companion object {
            const val MAX_CATCH_UP_PAGES = 5
        }
    }
