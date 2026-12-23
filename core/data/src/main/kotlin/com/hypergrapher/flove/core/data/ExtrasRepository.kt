package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.GameDocumentEntity
import com.hypergrapher.flove.core.database.GamesDao
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.games.BucketItem
import com.hypergrapher.flove.core.model.games.CheckIn
import com.hypergrapher.flove.core.model.games.CheckInValue
import com.hypergrapher.flove.core.model.games.DateIdea
import com.hypergrapher.flove.core.model.games.DateIdeas
import com.hypergrapher.flove.core.model.games.ExtrasState
import com.hypergrapher.flove.core.model.games.MatchRules
import com.hypergrapher.flove.core.network.ExtrasDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Explore's extras (docs/design/13-explore-games.md §9). Room holds the last state, so every screen opens at once and
 * reads without internet. A check-in in progress is a draft on this phone and goes out as a whole when I finish it.
 */
@Singleton
@Suppress("TooManyFunctions") // the calls of one server area
class ExtrasRepository
    @Inject
    constructor(
        private val source: ExtrasDataSource,
        private val dao: GamesDao,
        private val session: SessionRepository,
        private val games: GamesRepository,
        private val clock: Clock,
    ) {
        private val json = Json { ignoreUnknownKeys = true }
        private val draftLock = Mutex()
        private val seenLock = Mutex()

        /** Check-ins on a screen right now; a message signal refetches these. */
        private val watched = ConcurrentHashMap<String, AtomicInteger>()

        private fun me(): String? = (session.state.value as? SessionState.SignedIn)?.userId

        /** Null until the first fetch on this phone. */
        val state: Flow<ExtrasState?> =
            dao.observeDocument(STATE).distinctUntilChanged().map { decode(it, ExtrasState.serializer()) }

        suspend fun refresh(): Outcome<Unit> {
            games.dropOtherCouplesCache()
            return store(STATE, ExtrasState.serializer()) { source.state() }
                .also { if (it is Outcome.Success) pruneDrafts() }
        }

        /** A draft whose week is over can't be sent any more (L7); the one on the screen says so itself. */
        private suspend fun pruneDrafts() {
            val state = decode(dao.document(STATE), ExtrasState.serializer()) ?: return
            val keep = listOfNotNull(state.checkin?.id, state.lateCheckin?.id) + watched.keys
            dao.pruneDrafts(keep.map(::draftKey))
        }

        private suspend fun <T> change(call: suspend () -> T): Outcome<T> =
            runCatchingFlove { call() }.also { if (it is Outcome.Success) refresh() }

        // --- the check-in ---

        /** One check-in as last fetched; null until then. */
        fun checkIn(id: String): Flow<CheckIn?> =
            dao.observeDocument(checkInKey(id)).distinctUntilChanged().map { decode(it, CheckIn.serializer()) }

        /** This week's check-in, ready to answer. */
        suspend fun startCheckIn(): Outcome<String> =
            when (val started = runCatchingFlove { source.startCheckIn() }) {
                is Outcome.Failure -> {
                    started
                }

                is Outcome.Success -> {
                    keep(started.value)
                    refresh()
                    Outcome.Success(started.value.id)
                }
            }

        suspend fun refreshCheckIn(id: String): Outcome<Unit> =
            store(checkInKey(id), CheckIn.serializer()) { source.checkIn(id) }

        /** Keeps a check-in fresh while [block] runs (it is on screen). */
        suspend fun watchingCheckIn(
            id: String,
            block: suspend () -> Unit,
        ) {
            watched.getOrPut(id) { AtomicInteger() }.incrementAndGet()
            try {
                block()
            } finally {
                if (watched[id]?.decrementAndGet() == 0) watched.remove(id)
            }
        }

        /** My answers on this phone; a null value is one I took back. */
        fun draft(id: String): Flow<Map<String, CheckInValue?>> =
            dao.observeDocument(draftKey(id)).distinctUntilChanged().map { decode(it, DRAFT).orEmpty() }

        suspend fun answerCheckIn(
            id: String,
            question: String,
            value: CheckInValue?,
        ) = draftLock.withLock {
            val draft = decode(dao.document(draftKey(id)), DRAFT).orEmpty() + (question to value)
            dao.put(document(draftKey(id), json.encodeToString(DRAFT, draft)))
        }

        /**
         * Sends what I said to the questions of this check-in and finishes my part. The draft goes once the server has it,
         * or once it says that the week is over. When the questions are not the ones this phone has, they are fetched again.
         */
        suspend fun finishCheckIn(id: String): Outcome<Unit> =
            draftLock.withLock {
                val asked = known(id)?.cards?.map { it.question.key }
                val draft =
                    decode(dao.document(draftKey(id)), DRAFT)
                        .orEmpty()
                        .filterKeys { asked == null || it in asked }
                when (val sent = runCatchingFlove { source.answerCheckIn(id, draft, done = true) }) {
                    is Outcome.Failure -> {
                        when (sent.error) {
                            FloveError.Expired -> {
                                dao.remove(draftKey(id))
                                refresh()
                            }

                            is FloveError.Validation -> {
                                refreshCheckIn(id)
                            }

                            else -> {
                                Unit
                            }
                        }
                        sent
                    }

                    is Outcome.Success -> {
                        keep(sent.value)
                        dao.remove(draftKey(id))
                        refresh()
                        if (sent.value.experiment != null) games.refreshLearned()
                        Outcome.Success(Unit)
                    }
                }
            }

        private suspend fun known(id: String): CheckIn? =
            decode(dao.document(checkInKey(id)), CheckIn.serializer())
                ?: decode(dao.document(STATE), ExtrasState.serializer())?.checkIns?.firstOrNull { it.id == id }

        suspend fun markRevealed(id: String): Outcome<Unit> =
            change { source.markCheckInRevealed(id) }.also { if (it is Outcome.Success) refreshCheckIn(id) }

        suspend fun react(
            id: String,
            cardId: String,
            reaction: String?,
        ): Outcome<Unit> =
            runCatchingFlove { source.reactCheckIn(cardId, reaction) }
                .also { if (it is Outcome.Success) refreshCheckIn(id) }

        /** "One more week" of the experiment. */
        suspend fun extendExperiment(
            id: String,
            experimentId: String,
        ): Outcome<Unit> =
            runCatchingFlove { source.extendExperiment(experimentId, id) }.also {
                if (it is Outcome.Success) {
                    refreshCheckIn(id)
                    games.refreshLearned()
                }
            }

        suspend fun thread(cardId: String): Outcome<List<ThreadMessage>> = runCatchingFlove { source.thread(cardId) }

        suspend fun post(
            id: String,
            cardId: String,
            body: String,
        ): Outcome<ThreadMessage> {
            val user = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            return runCatchingFlove { source.postMessage(cardId, user, body) }
                .also { if (it is Outcome.Success) refreshCheckIn(id) }
        }

        suspend fun markThreadRead(cardId: String): Outcome<Unit> = runCatchingFlove { source.markThreadRead(cardId) }

        // --- date ideas, cup, bucket list ---

        suspend fun dateIdeas(tag: String?): Outcome<DateIdeas> = runCatchingFlove { source.dateIdeas(tag) }

        /** True when it is a match; only then is there anything new in the state (review M16 M2). */
        suspend fun vote(
            ideaId: String,
            vote: String,
        ): Outcome<Boolean> =
            runCatchingFlove { source.voteDateIdea(ideaId, vote) }
                .also { if (it is Outcome.Success && it.value) refresh() }

        /** Matches this phone has not shown yet, the newest first; none before [prepareMatches] ran once. */
        val unseenMatches: Flow<List<DateIdea>> =
            combine(state, dao.observeDocument(MATCHES_SEEN).distinctUntilChanged()) { state, seen ->
                decode(seen, SEEN)?.let { MatchRules.unseen(state?.matches.orEmpty(), it) }.orEmpty()
            }

        /** The first time on this phone, old matches are no news. */
        suspend fun prepareMatches() =
            seenLock.withLock {
                val matches = decode(dao.document(STATE), ExtrasState.serializer())?.matches
                if (matches != null && dao.document(MATCHES_SEEN) == null) {
                    keepSeen(MatchRules.firstSeen(matches, clock.now()))
                }
            }

        /** "It's a match" was on the screen. */
        suspend fun markMatchSeen(ideaId: String) =
            seenLock.withLock {
                val matches = decode(dao.document(STATE), ExtrasState.serializer())?.matches.orEmpty()
                keepSeen(MatchRules.seenAfter(matches, decode(dao.document(MATCHES_SEEN), SEEN).orEmpty(), ideaId))
            }

        private suspend fun keepSeen(ids: Set<String>) = dao.put(document(MATCHES_SEEN, json.encodeToString(SEEN, ids)))

        suspend fun saveCup(scores: Map<String, Int>): Outcome<Unit> =
            change {
                source.saveCup(scores)
                Unit
            }

        suspend fun addToBucket(
            title: String,
            source: String = BucketItem.MANUAL,
            sourceKey: String? = null,
        ): Outcome<Unit> = change { this.source.addBucketItem(title.trim(), source, sourceKey) }

        /** Ticks on the phone at once; a refused tick goes back. */
        suspend fun setDone(
            itemId: String,
            done: Boolean,
        ): Outcome<Unit> {
            val before = dao.document(STATE)
            val user = me()
            patch { items ->
                items.map {
                    if (it.id != itemId) return@map it
                    it.copy(doneAt = clock.now().takeIf { done }, doneBy = user.takeIf { done })
                }
            }
            return change { source.setBucketItemDone(itemId, done) }
                .also { if (it is Outcome.Failure && before != null) dao.put(document(STATE, before)) }
        }

        suspend fun deleteFromBucket(itemId: String): Outcome<Unit> = change { source.deleteBucketItem(itemId) }

        private suspend fun patch(items: (List<BucketItem>) -> List<BucketItem>) {
            val now = decode(dao.document(STATE), ExtrasState.serializer()) ?: return
            val next = now.copy(bucket = items(now.bucket))
            dao.put(document(STATE, json.encodeToString(ExtrasState.serializer(), next)))
        }

        /** A change signal arrived: the state, and the check-ins this phone knows from it. */
        suspend fun onSync() {
            val before = decode(dao.document(STATE), ExtrasState.serializer())
            refresh()
            before?.checkIns.orEmpty().forEach { c ->
                if (dao.document(checkInKey(c.id)) != null) refreshCheckIn(c.id)
            }
        }

        /** A message somewhere: only a check-in on the screen has something new to show (review M16 M2). */
        suspend fun onThread() = watched.keys.forEach { refreshCheckIn(it) }

        // --- documents ---

        private fun document(
            key: String,
            json: String,
        ) = GameDocumentEntity(key, json, clock.now().toEpochMilli())

        private suspend fun keep(checkIn: CheckIn) = store(checkInKey(checkIn.id), CheckIn.serializer()) { checkIn }

        private suspend fun <T> store(
            key: String,
            serializer: KSerializer<T>,
            fetch: suspend () -> T,
        ): Outcome<Unit> {
            val user = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            val fetched = runCatchingFlove { fetch() }
            if (fetched !is Outcome.Success) return fetched as Outcome.Failure
            val written = document(key, json.encodeToString(serializer, fetched.value))
            val kept = dao.putIf({ me() == user }, written)
            return if (kept) Outcome.Success(Unit) else Outcome.Failure(FloveError.Unauthorized)
        }

        private fun <T> decode(
            text: String?,
            serializer: KSerializer<T>,
        ): T? = text?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }

        private companion object {
            const val STATE = "extras"
            const val MATCHES_SEEN = "extras-matches-seen"
            val SEEN = SetSerializer(String.serializer())
            val DRAFT = MapSerializer(String.serializer(), CheckInValue.serializer().nullable)

            fun checkInKey(id: String) = "checkin:$id"

            fun draftKey(id: String) = "checkin-draft:$id"
        }
    }

/** Something of the extras changed on the other phone, or the channel (re)joined. */
@Singleton
class ExtrasSyncAction
    @Inject
    constructor(
        private val extras: ExtrasRepository,
        private val games: GamesRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) {
            extras.onSync()
            // a finished check-in can answer the experiment
            games.refreshLearned()
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class ExtrasSyncModule {
    @Binds
    @IntoMap
    @StringKey("checkin_done")
    abstract fun checkIn(impl: ExtrasSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("date_idea_match")
    abstract fun match(impl: ExtrasSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("bucket_item_added")
    abstract fun added(impl: ExtrasSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("bucket_item_done")
    abstract fun done(impl: ExtrasSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("extras_changed")
    abstract fun changed(impl: ExtrasSyncAction): SyncAction
}
