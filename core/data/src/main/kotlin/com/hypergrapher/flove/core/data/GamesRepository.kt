package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.FloveLog
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.GameDocumentEntity
import com.hypergrapher.flove.core.database.GameQueueEntity
import com.hypergrapher.flove.core.database.GamesDao
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.games.DeckPrompts
import com.hypergrapher.flove.core.model.games.Experiment
import com.hypergrapher.flove.core.model.games.ExploreState
import com.hypergrapher.flove.core.model.games.GameHistory
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.GrowthWish
import com.hypergrapher.flove.core.model.games.LearnedSummary
import com.hypergrapher.flove.core.model.games.PendingAnswers
import com.hypergrapher.flove.core.model.games.PendingTurn
import com.hypergrapher.flove.core.network.GamesDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/** Something I did that the server did not take (review M14 H1); the screen of that round says so. */
data class RefusedTurn(
    val roundId: String,
    val action: PendingTurn.Action,
    val promptId: String?,
    val reason: FloveError,
)

/** Asks for another try once the phone is online again, even when the app is closed by then. */
fun interface GameSendLater {
    fun whenOnline()
}

/**
 * Explore and the games (docs/design/13-explore-games.md). Room holds the last Explore state and the rounds, so both
 * open instantly; the server decides everything. Answers go into a queue in Room first and are sent in order: a card
 * never waits for the network, and an answer given offline survives the app being closed.
 */
@Singleton
@Suppress("TooManyFunctions") // the calls of one server area
class GamesRepository
    @Inject
    constructor(
        private val source: GamesDataSource,
        private val dao: GamesDao,
        private val session: SessionRepository,
        private val couples: CurrentCouple,
        private val clock: Clock,
        private val sendLater: GameSendLater,
    ) {
        private val json = Json { ignoreUnknownKeys = true }
        private val exploreLock = Mutex()
        private val queueLock = Mutex()
        private val refusedTurns = MutableStateFlow<List<RefusedTurn>>(emptyList())

        /** What the server refused and no screen has shown yet; a round opened later still hears of it. */
        val refused: StateFlow<List<RefusedTurn>> = refusedTurns.asStateFlow()

        fun refusalShown(turn: RefusedTurn) = refusedTurns.update { it - turn }

        /** Rounds on a screen right now; a change signal refreshes these. */
        private val watched = ConcurrentHashMap<String, AtomicInteger>()

        private fun me(): String? = (session.state.value as? SessionState.SignedIn)?.userId

        // --- Explore ---

        /** Null until the first fetch on this phone. */
        val explore: Flow<ExploreState?> =
            dao.observeDocument(EXPLORE).distinctUntilChanged().map { decode(it, ExploreState.serializer()) }

        suspend fun refreshExplore(): Outcome<Unit> {
            dropOtherCouplesCache()
            return exploreLock.withLock {
                store(EXPLORE, ExploreState.serializer()) { source.exploreState() }
                    .also { if (it is Outcome.Success) pruneOldRounds() }
            }
        }

        /** After re-pairing nothing of the couple before stays, neither cached nor waiting to be sent (L7). */
        internal suspend fun dropOtherCouplesCache() {
            val couple = couples.coupleId.first() ?: return
            val stored = dao.document(COUPLE)
            if (stored == couple) return
            val marker = document(COUPLE, couple)
            if (stored == null) dao.put(marker) else dao.startOver(marker)
        }

        private suspend fun pruneOldRounds() {
            val state = decode(dao.document(EXPLORE), ExploreState.serializer()) ?: return
            val keep = (state.open + state.reveal + state.recent).map { roundKey(it.id) }
            dao.pruneRounds(keep, clock.now().minus(ROUND_KEPT).toEpochMilli())
        }

        private fun document(
            key: String,
            json: String,
        ) = GameDocumentEntity(key, json, clock.now().toEpochMilli())

        suspend fun deckPrompts(deckKey: String): Outcome<DeckPrompts> =
            runCatchingFlove { source.deckPrompts(deckKey) }

        suspend fun setComfort(level: Int): Outcome<Unit> =
            runCatchingFlove {
                source.setComfort(level)
                Unit
            }.also { if (it is Outcome.Success) refreshExplore() }

        suspend fun history(
            before: Instant? = null,
            typeKey: String? = null,
        ): Outcome<GameHistory> = runCatchingFlove { source.history(before, typeKey) }

        // --- what we've learned ---

        /** Null until the first fetch on this phone. */
        val learned: Flow<LearnedSummary?> =
            dao.observeDocument(LEARNED).distinctUntilChanged().map { decode(it, LearnedSummary.serializer()) }

        suspend fun refreshLearned(): Outcome<Unit> =
            store(LEARNED, LearnedSummary.serializer()) { source.learnedSummary() }

        /** Keeps What we've learned fresh while [block] runs (it is on screen). */
        suspend fun watchingLearned(block: suspend () -> Unit) = watching(LEARNED, block)

        /** Turns the wish of [fromUserId] into this week's experiment; it replaces the one before it. */
        suspend fun startExperiment(
            roundId: String,
            fromUserId: String,
        ): Outcome<Unit> =
            change(roundId) { source.startExperiment(roundId, fromUserId) }
                .also { if (it is Outcome.Success) refreshLearned() }

        suspend fun setExperimentStatus(
            experiment: Experiment,
            status: String,
        ): Outcome<Unit> =
            change(experiment.roundId) { source.setExperimentStatus(experiment.id, status) }
                .also { if (it is Outcome.Success) refreshLearned() }

        suspend fun setPauseWord(
            roundId: String,
            word: String,
        ): Outcome<Unit> = change(roundId) { source.setPauseWord(word) }

        // --- a round ---

        /** The round with my waiting answers already in it; null until it was fetched once. */
        fun observeRound(roundId: String): Flow<GameRound?> =
            combine(
                dao.observeDocument(roundKey(roundId)).distinctUntilChanged(),
                dao.observeQueue(roundId).distinctUntilChanged(),
            ) { stored, queue ->
                decode(stored, GameRound.serializer())?.let { PendingAnswers.apply(it, queue.map(::toTurn)) }
            }

        suspend fun refreshRound(roundId: String): Outcome<Unit> {
            // While answers wait, the server's copy is older than the phone's; they are sent first.
            sendQueue()
            // not while an answer goes out: the copy fetched before it would land after it and take it off the screen
            return queueLock.withLock {
                store(roundKey(roundId), GameRound.serializer()) { source.round(roundId) }
            }
        }

        /** Keeps a round fresh while [block] runs (it is on screen). */
        suspend fun watching(
            roundId: String,
            block: suspend () -> Unit,
        ) {
            watched.getOrPut(roundId) { AtomicInteger() }.incrementAndGet()
            try {
                block()
            } finally {
                if (watched[roundId]?.decrementAndGet() == 0) watched.remove(roundId)
            }
        }

        /** Starts a round of the deck, or finds the open one, and has it on the phone when it returns. */
        suspend fun start(
            deckKey: String,
            live: Boolean,
        ): Outcome<String> {
            val started = runCatchingFlove { source.startRound(deckKey, live) }
            if (started is Outcome.Success) {
                refreshRound(started.value)
                refreshExplore()
            }
            return started
        }

        suspend fun answer(
            roundId: String,
            promptId: String,
            role: String,
            value: GameValue,
        ) = enqueue(PendingTurn(roundId, PendingTurn.Action.Answer, promptId, role, value))

        /** Passes the whole card, or only my [role] of it. */
        suspend fun pass(
            roundId: String,
            promptId: String,
            role: String? = null,
        ) = enqueue(PendingTurn(roundId, PendingTurn.Action.Pass, promptId, role))

        /** The check-up's area and wish; it goes out before my turn is finished. */
        suspend fun setGrowth(
            roundId: String,
            growth: GrowthWish,
        ) = enqueue(PendingTurn(roundId, PendingTurn.Action.Growth, growth = growth))

        suspend fun finish(roundId: String) = enqueue(PendingTurn(roundId, PendingTurn.Action.Finish))

        suspend fun markRevealed(roundId: String): Outcome<Unit> =
            runCatchingFlove { source.markRevealed(roundId) }.also { if (it is Outcome.Success) refreshExplore() }

        suspend fun react(
            roundId: String,
            promptId: String,
            reaction: String?,
        ): Outcome<Unit> = change(roundId) { source.react(promptId, reaction) }

        suspend fun nudge(roundId: String): Outcome<Unit> = change(roundId) { source.nudge(roundId) }

        suspend fun end(roundId: String): Outcome<Unit> =
            change(roundId) { source.endRound(roundId) }.also { if (it is Outcome.Success) refreshExplore() }

        suspend fun deleteAnswer(
            roundId: String,
            promptId: String,
            role: String,
        ): Outcome<Unit> = change(roundId) { source.deleteAnswer(promptId, role) }

        suspend fun setAnswerPrivate(
            roundId: String,
            promptId: String,
            role: String,
            private: Boolean,
        ): Outcome<Unit> = change(roundId) { source.setAnswerPrivate(promptId, role, private) }

        suspend fun thread(promptId: String): Outcome<List<ThreadMessage>> =
            runCatchingFlove { source.thread(promptId) }

        suspend fun post(
            roundId: String,
            promptId: String,
            body: String,
        ): Outcome<ThreadMessage> {
            val user = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            return runCatchingFlove { source.postMessage(promptId, user, body) }
                .also { if (it is Outcome.Success) refreshRound(roundId) }
        }

        suspend fun markThreadRead(promptId: String): Outcome<Unit> =
            runCatchingFlove { source.markThreadRead(promptId) }

        /** A change signal arrived: what waited goes out, then Explore and the rounds on screen are fetched again. */
        suspend fun refresh() {
            sendQueue()
            refreshExplore()
            watched.keys.forEach { if (it == LEARNED) refreshLearned() else refreshRound(it) }
        }

        private suspend fun change(
            roundId: String,
            call: suspend () -> Unit,
        ): Outcome<Unit> = runCatchingFlove { call() }.also { if (it is Outcome.Success) refreshRound(roundId) }

        // --- the answer queue ---

        private suspend fun enqueue(turn: PendingTurn) {
            dao.enqueue(
                GameQueueEntity(
                    roundId = turn.roundId,
                    action = turn.action.name,
                    promptId = turn.promptId,
                    role = turn.role,
                    value =
                        turn.value?.let { json.encodeToString(GameValue.serializer(), it) }
                            ?: turn.growth?.let { json.encodeToString(GrowthWish.serializer(), it) },
                ),
            )
            sendQueue()
        }

        /**
         * Sends what waits, oldest first, one run at a time. A connection problem stops the run and asks for another
         * try later; another server error holds only that round's rows. An answer the server refuses (the card is
         * already open, the round ended) is dropped, the round is fetched again so the phone shows what counts, and
         * [refused] tells the screen.
         */
        suspend fun sendQueue() {
            dropOtherCouplesCache()
            queueLock.withLock {
                val run = QueueRun()
                var row = dao.nextInQueue()
                while (row != null) {
                    sendRow(row, run)
                    row = if (run.offline) null else dao.nextInQueueExcept(run.held.toList())
                }
                run.changed.forEach { id -> store(roundKey(id), GameRound.serializer()) { source.round(id) } }
                // only now: the screen looks at the round as the server has it to choose its words
                refusedTurns.update { it + run.refused }
                if (run.changed.isNotEmpty()) refreshExplore()
            }
        }

        /** What one run of the queue learned. */
        private class QueueRun {
            val changed = mutableSetOf<String>()
            val held = mutableSetOf<String>()
            val refused = mutableListOf<RefusedTurn>()
            var offline = false
        }

        private suspend fun sendRow(
            row: GameQueueEntity,
            run: QueueRun,
        ) {
            val turn = toTurn(row)
            val error = (runCatchingFlove { send(turn) } as? Outcome.Failure)?.error
            if (error == null) {
                confirm(row, turn)
                if (turn.action == PendingTurn.Action.Finish || isPerPrompt(row.roundId)) run.changed += row.roundId
                return
            }
            if (waits(error) && row.attempts < MAX_ATTEMPTS) {
                if (error != FloveError.Network) dao.countAttempt(row.id)
                sendLater.whenOnline()
                if (error == FloveError.Network) run.offline = true else run.held += row.roundId
                return
            }
            FloveLog.w("games", "answer refused: $error")
            dao.dequeue(row.id)
            run.changed += row.roundId
            run.refused += RefusedTurn(row.roundId, turn.action, turn.promptId, error)
        }

        private fun waits(error: FloveError): Boolean =
            error == FloveError.Network || error == FloveError.Unknown || error == FloveError.Unauthorized

        private suspend fun send(turn: PendingTurn) {
            when (turn.action) {
                PendingTurn.Action.Answer -> {
                    source.answer(checkNotNull(turn.promptId), checkNotNull(turn.role), checkNotNull(turn.value))
                }

                PendingTurn.Action.Pass -> {
                    source.pass(checkNotNull(turn.promptId), turn.role)
                }

                PendingTurn.Action.Growth -> {
                    source.setGrowth(turn.roundId, checkNotNull(turn.growth))
                }

                PendingTurn.Action.Finish -> {
                    source.finishTurn(turn.roundId)
                }
            }
        }

        private suspend fun confirm(
            row: GameQueueEntity,
            turn: PendingTurn,
        ) {
            val stored = decode(dao.document(roundKey(row.roundId)), GameRound.serializer())
            val document =
                stored?.let {
                    val next = PendingAnswers.apply(it, listOf(turn))
                    document(roundKey(row.roundId), json.encodeToString(GameRound.serializer(), next))
                }
            dao.confirm(row.id, document)
        }

        private suspend fun isPerPrompt(roundId: String): Boolean =
            decode(dao.document(roundKey(roundId)), GameRound.serializer())?.card?.perPrompt == true

        private fun toTurn(row: GameQueueEntity): PendingTurn {
            val action = PendingTurn.Action.valueOf(row.action)
            val growth = action == PendingTurn.Action.Growth
            return PendingTurn(
                roundId = row.roundId,
                action = action,
                promptId = row.promptId,
                role = row.role,
                value = row.value?.takeUnless { growth }?.let { json.decodeFromString(GameValue.serializer(), it) },
                growth = row.value?.takeIf { growth }?.let { json.decodeFromString(GrowthWish.serializer(), it) },
            )
        }

        // --- documents ---

        private suspend fun <T> store(
            key: String,
            serializer: KSerializer<T>,
            fetch: suspend () -> T,
        ): Outcome<Unit> {
            val user = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            return when (val fetched = runCatchingFlove { fetch() }) {
                is Outcome.Failure -> {
                    fetched
                }

                is Outcome.Success -> {
                    val written = document(key, json.encodeToString(serializer, fetched.value))
                    if (dao.putIf({ me() == user }, written)) {
                        Outcome.Success(Unit)
                    } else {
                        Outcome.Failure(FloveError.Unauthorized)
                    }
                }
            }
        }

        /** A document an older app version wrote may not fit any more; it is then fetched again. */
        private fun <T> decode(
            text: String?,
            serializer: KSerializer<T>,
        ): T? = text?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }

        private companion object {
            const val EXPLORE = "explore"
            const val LEARNED = "learned"
            const val COUPLE = "couple"
            const val MAX_ATTEMPTS = 5
            val ROUND_KEPT: Duration = Duration.ofDays(30)

            fun roundKey(id: String) = "round:$id"
        }
    }

/** A game event arrived, or the channel (re)joined: the queue goes out and the game state is fetched again. */
@Singleton
class GamesSyncAction
    @Inject
    constructor(
        private val games: GamesRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) = games.refresh()
    }

@Singleton
class WorkGameSendLater
    @Inject
    constructor(
        @ApplicationContext private val context: android.content.Context,
    ) : GameSendLater {
        override fun whenOnline() = SyncWorker.enqueueRetry(context, "game_changed")
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class GamesSyncModule {
    @Binds
    abstract fun sendLater(impl: WorkGameSendLater): GameSendLater

    @Binds
    @IntoMap
    @StringKey("game_turn")
    abstract fun turn(impl: GamesSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("game_finished")
    abstract fun finished(impl: GamesSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("game_changed")
    abstract fun changed(impl: GamesSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("game_reaction")
    abstract fun reaction(impl: GamesSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("game_experiment_set")
    abstract fun experiment(impl: GamesSyncAction): SyncAction
}
