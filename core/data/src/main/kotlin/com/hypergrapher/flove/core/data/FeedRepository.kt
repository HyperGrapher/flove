package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.FeedEventDao
import com.hypergrapher.flove.core.database.FeedReadEntity
import com.hypergrapher.flove.core.database.FeedStateDao
import com.hypergrapher.flove.core.database.toEntity
import com.hypergrapher.flove.core.database.toModel
import com.hypergrapher.flove.core.model.FeedCursor
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.feed.AnsweredQuestion
import com.hypergrapher.flove.core.model.feed.FeedBuilder
import com.hypergrapher.flove.core.model.feed.FeedContext
import com.hypergrapher.flove.core.model.feed.FeedItem
import com.hypergrapher.flove.core.network.FeedDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** The change signal's local copy. M08 builds the feed screen and the "Needs you" query on top of it. */
@Singleton
class FeedRepository
    @Inject
    constructor(
        private val dao: FeedEventDao,
        private val state: FeedStateDao,
        private val source: FeedDataSource,
    ) {
        /**
         * The feed as the screen shows it: the newest [limit] cached events with their unread and Needs-you state for
         * [me]. Read marks and my answers come from Room, so the state updates the moment a row is opened.
         */
        fun observeItems(
            me: String,
            coupleId: String,
            limit: Int = FEED_WINDOW,
        ): Flow<List<FeedItem>> =
            combine(
                dao.observeRecent(coupleId, limit),
                state.observeReadIds(),
                state.observeAnswered(me),
            ) { events, reads, answered ->
                FeedBuilder.items(
                    events = events.map { it.toModel() },
                    context =
                        FeedContext(
                            me = me,
                            readEventIds = reads.toSet(),
                            myAnswers = answered.map { AnsweredQuestion(it.setId, it.questionKey) }.toSet(),
                        ),
                )
            }

        /**
         * Opening rows marks them read at once on this phone; the server is told afterwards. A failed call keeps the
         * local marks, so the phone never shows a row as unread again because the network dropped.
         */
        suspend fun markRead(ids: List<String>): Outcome<Unit> {
            if (ids.isEmpty()) return Outcome.Success(Unit)
            state.markRead(ids.map { FeedReadEntity(it, readAt = nowMicros()) })
            return runCatchingFlove { source.markRead(ids) }
        }

        suspend fun markAllRead(coupleId: String): Outcome<Unit> {
            state.markAllRead(coupleId, nowMicros())
            return runCatchingFlove { source.markAllRead() }
        }

        private fun nowMicros(): Long =
            Instant.now().let { it.epochSecond * MICROS_PER_SECOND + it.nano / NANOS_PER_MICRO }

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

            /** Events the feed keeps in view: the first screens. Older pages arrive with the Paging work. */
            const val FEED_WINDOW = 200
        }
    }

private const val MICROS_PER_SECOND = 1_000_000L
private const val NANOS_PER_MICRO = 1_000L
