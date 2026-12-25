package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.FeedEventDao
import com.hypergrapher.flove.core.database.FeedItemInfo
import com.hypergrapher.flove.core.database.FeedReadEntity
import com.hypergrapher.flove.core.database.FeedStateDao
import com.hypergrapher.flove.core.database.toEntity
import com.hypergrapher.flove.core.database.toModel
import com.hypergrapher.flove.core.model.FeedCursor
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.calendar.CalendarRules
import com.hypergrapher.flove.core.model.calendar.EventAnswerState
import com.hypergrapher.flove.core.model.feed.CoupleDay
import com.hypergrapher.flove.core.model.feed.DayRule
import com.hypergrapher.flove.core.model.feed.FeedBuilder
import com.hypergrapher.flove.core.model.feed.FeedContext
import com.hypergrapher.flove.core.model.feed.FeedItem
import com.hypergrapher.flove.core.model.games.ExploreState
import com.hypergrapher.flove.core.model.games.ExtrasState
import com.hypergrapher.flove.core.network.FeedDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** The feed as the screens show it: everything the phone knows about me, my couple's today and the rows' state. */
data class FeedSnapshot(
    val me: String,
    val coupleId: String,
    val today: LocalDate,
    val items: List<FeedItem>,
)

private data class FeedKey(
    val me: String,
    val coupleId: String,
    val rule: DayRule,
)

/**
 * The change signal's local copy and the feed built from it. [feed] is one shared flow: the Feed screen and the tab
 * badge read the same snapshot, so the 200-event pipeline runs once (review M08 M8).
 */
@Singleton
@Suppress("LongParameterList")
class FeedRepository
    @Inject
    constructor(
        private val dao: FeedEventDao,
        private val state: FeedStateDao,
        private val source: FeedDataSource,
        private val questions: QuestionsRepository,
        private val rituals: RitualsRepository,
        private val memories: MemoriesRepository,
        private val letters: LettersRepository,
        private val calendar: CalendarRepository,
        private val games: GamesRepository,
        private val extras: ExtrasRepository,
        private val location: LocationRepository,
        private val songs: SongsRepository,
        private val rounds: RoundsRepository,
        private val who: WhoRepository,
        private val listen: ListenTogether,
        private val session: SessionRepository,
        private val couples: CoupleRepository,
        private val clock: Clock,
        @ApplicationScope scope: CoroutineScope,
    ) {
        private val flushLock = Mutex()

        /** Null until the first snapshot (or while signed out / unpaired). */
        @OptIn(ExperimentalCoroutinesApi::class)
        val feed: StateFlow<FeedSnapshot?> =
            combine(session.state, couples.observe()) { sessionState, snapshot ->
                val me = (sessionState as? SessionState.SignedIn)?.userId
                val couple = snapshot?.couple
                if (me == null || couple == null) {
                    null
                } else {
                    FeedKey(me, couple.id, couple.dayRule)
                }
            }.distinctUntilChanged()
                .flatMapLatest { key -> if (key == null) flowOf(null) else observe(key) }
                .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        private fun observe(key: FeedKey): Flow<FeedSnapshot> =
            combine(
                dao.observeRecent(key.coupleId, FEED_WINDOW),
                state.observeReadIds(key.coupleId, FEED_WINDOW),
                state.observeItemInfo(key.me, key.coupleId, FEED_WINDOW),
                todayOf(key),
                combine(
                    rituals.observeMyRatedDays(key.me),
                    memories.observeFeedInfo(key.me),
                    letters.observeDeliveredToIds(key.me),
                    calendar.observeAnswerStates(),
                    combine(
                        games.explore,
                        extras.state,
                        location.state,
                        songs.feedInfo,
                        combine(rounds.feedInfo, who.feedInfo, listen.asksMe) { rounds, who, asked ->
                            val waiting = rounds + who
                            waiting.copy(mine = waiting.mine + setOfNotNull(asked))
                        },
                    ) { explore, state, where, songs, rounds ->
                        LaterSide(explore, state, where?.asked == true, songs, rounds)
                    },
                ) { days, info, opened, eventStates, later ->
                    FeedSide(days, info, opened, eventStates, later)
                },
            ) { events, reads, infos, today, side ->
                FeedSnapshot(
                    me = key.me,
                    coupleId = key.coupleId,
                    today = today,
                    items =
                        FeedBuilder.items(
                            events = events.map { it.toModel() },
                            context =
                                context(
                                    me = key.me,
                                    reads = reads,
                                    infos = infos,
                                    today = today,
                                    ratedDays = side.ratedDays,
                                    memoryInfo = side.memoryInfo,
                                    deliveredLetters = side.deliveredLetters,
                                    awaitingEvents =
                                        CalendarRules.awaitingMyAnswer(
                                            side.eventStates,
                                            key.me,
                                            clock.now(),
                                        ),
                                    explore = side.later.explore,
                                ).copy(
                                    checkInIds = waitingCheckIns(side.later.extras),
                                    locationAsked = side.later.locationAsked,
                                    songs = side.later.songs.songs,
                                    songsComplete = side.later.songs.complete,
                                    guessIds = side.later.rounds.mine,
                                    roundIds = side.later.rounds.all,
                                ),
                        ),
                )
            }

        /** The couple's today, looked at again every minute so the day changes while the screen is open. */
        private fun todayOf(key: FeedKey): Flow<LocalDate> =
            flow {
                while (true) {
                    emit(CoupleDay.today(clock.now(), key.rule))
                    delay(TODAY_CHECK_MS)
                }
            }.distinctUntilChanged()

        /** What the feed's rules read besides the events themselves (one combine, so it stays a single flow). */
        private data class FeedSide(
            val ratedDays: Set<LocalDate>,
            val memoryInfo: MemoriesFeedInfo,
            val deliveredLetters: Set<String>,
            val eventStates: List<EventAnswerState>,
            val later: LaterSide,
        )

        private data class LaterSide(
            val explore: ExploreState?,
            val extras: ExtrasState?,
            val locationAsked: Boolean,
            val songs: SongsFeedInfo,
            val rounds: RoundsFeedInfo,
        )

        private fun waitingCheckIns(state: ExtrasState?): Set<String> =
            state
                ?.checkIns
                .orEmpty()
                .filter { if (it.open) !it.revealed else it.partnerDone && !it.mineDone }
                .map { it.id }
                .toSet()

        private fun context(
            me: String,
            reads: List<String>,
            infos: List<FeedItemInfo>,
            today: LocalDate,
            ratedDays: Set<LocalDate>,
            memoryInfo: MemoriesFeedInfo,
            deliveredLetters: Set<String>,
            awaitingEvents: Set<String>,
            explore: ExploreState?,
        ) = FeedContext(
            me = me,
            readEventIds = reads.toSet(),
            myAnswers = emptySet(),
            today = today,
            openItemIds = infos.filter { it.open }.map { it.itemId }.toSet(),
            titles = infos.associate { it.itemId to it.prompt } + memoryInfo.titles,
            myRatedDays = ratedDays,
            now = clock.now(),
            memoryIds = memoryInfo.ids,
            memoriesComplete = memoryInfo.complete,
            myMemorySideIds = memoryInfo.mySideIds,
            deliveredLetterIds = deliveredLetters,
            awaitingEventIds = awaitingEvents,
            gameTurnIds =
                explore
                    ?.open
                    ?.filter { it.myTurn }
                    ?.map { it.id }
                    .orEmpty()
                    .toSet(),
            gameRevealIds =
                explore
                    ?.reveal
                    ?.map { it.id }
                    .orEmpty()
                    .toSet(),
        )

        /**
         * Opening rows marks them read at once on this phone; the server is told afterwards. A failed call keeps the
         * marks as unsent and the next call sends them again (review M08 M6).
         */
        suspend fun markRead(ids: List<String>): Outcome<Unit> {
            if (ids.isEmpty()) return flushUnsynced()
            state.markRead(ids.map { FeedReadEntity(it, readAt = nowMicros()) })
            return flushUnsynced()
        }

        /** Reading a subject (the Reveal screen) reads every feed row about it (review M08 M1). */
        suspend fun markSubjectRead(subjectId: String): Outcome<Unit> {
            val coupleId =
                couples
                    .observe()
                    .first()
                    ?.couple
                    ?.id ?: return Outcome.Success(Unit)
            return markRead(state.eventIdsOfSubject(coupleId, subjectId))
        }

        /**
         * Marks everything read on this phone and returns the ids it newly marked, so the screen can offer Undo. The
         * server is told by [commitMarkAll] once the undo window is over.
         */
        suspend fun markAllReadLocally(coupleId: String): List<String> {
            val ids = state.unreadIds(coupleId)
            state.markRead(ids.map { FeedReadEntity(it, readAt = nowMicros()) })
            return ids
        }

        suspend fun undoMarkRead(ids: List<String>) = state.unmarkRead(ids)

        suspend fun commitMarkAll(): Outcome<Unit> {
            val result = runCatchingFlove { source.markAllRead() }
            if (result is Outcome.Success) state.setAllSynced()
            return result
        }

        /**
         * Sends every unsent mark to the server in batches of [MAX_IDS_PER_CALL]; stops at the first failure. One at a
         * time: two at once would both send the same rows.
         */
        suspend fun flushUnsynced(): Outcome<Unit> = flushLock.withLock { flush() }

        private suspend fun flush(): Outcome<Unit> {
            while (true) {
                val batch = state.unsynced(MAX_IDS_PER_CALL)
                if (batch.isEmpty()) return Outcome.Success(Unit)
                val result = runCatchingFlove { source.markRead(batch) }
                if (result is Outcome.Failure) return result
                state.setSynced(batch)
            }
        }

        private fun nowMicros(): Long =
            Instant.now().let { it.epochSecond * MICROS_PER_SECOND + it.nano / NANOS_PER_MICRO }

        /**
         * A partner's answer row of today or yesterday can only be judged ("Needs you") when its daily item is on this
         * phone, so missing items are fetched by id (one request per missing set; review M08 H2).
         */
        suspend fun fetchMissingQuestionItems(
            coupleId: String,
            today: LocalDate,
        ) {
            repeat(MAX_SET_FETCHES) {
                val missing = state.uncachedAnswerSubjects(coupleId, today.minusDays(1).toString()).firstOrNull()
                if (missing == null || questions.ensureItem(missing) is Outcome.Failure) return
            }
        }

        fun observeRecent(
            coupleId: String,
            limit: Int = FeedDataSource.FEED_PAGE_SIZE,
        ): Flow<List<FeedEvent>> = dao.observeRecent(coupleId, limit).map { rows -> rows.map { it.toModel() } }

        /** Hearts an appreciation (the recipient only), then pulls the new `appreciation_hearted` event. */
        suspend fun heartAppreciation(id: String): Outcome<Boolean> {
            val result = rituals.heartAppreciation(id)
            if (result is Outcome.Success) feed.value?.coupleId?.let { refreshLatest(it) }
            return result
        }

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
                    if (reachedCache || lastPage) {
                        flushUnsynced()
                        return@runCatchingFlove fetched
                    }
                    cursor = FeedCursor(last.createdAt, last.id)
                }
                fetched
            }

        private companion object {
            const val MAX_CATCH_UP_PAGES = 5

            /** Events the feed keeps in view: the first screens. Older pages arrive with the Paging work. */
            const val FEED_WINDOW = 200
            const val MAX_IDS_PER_CALL = 500
            const val MAX_SET_FETCHES = 4
            const val STOP_TIMEOUT_MS = 5_000L
            const val TODAY_CHECK_MS = 60_000L
        }
    }

private const val MICROS_PER_SECOND = 1_000_000L
private const val NANOS_PER_MICRO = 1_000L
