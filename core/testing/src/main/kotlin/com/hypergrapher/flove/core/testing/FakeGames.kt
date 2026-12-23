package com.hypergrapher.flove.core.testing

import com.hypergrapher.flove.core.data.ForegroundState
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.games.DeckPrompt
import com.hypergrapher.flove.core.model.games.DeckPrompts
import com.hypergrapher.flove.core.model.games.ExploreState
import com.hypergrapher.flove.core.model.games.GameAnswer
import com.hypergrapher.flove.core.model.games.GameHistory
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.Growth
import com.hypergrapher.flove.core.model.games.GrowthWish
import com.hypergrapher.flove.core.model.games.LearnedSummary
import com.hypergrapher.flove.core.model.games.RoundCard
import com.hypergrapher.flove.core.network.CardFlip
import com.hypergrapher.flove.core.network.GamePlace
import com.hypergrapher.flove.core.network.GamesDataSource
import com.hypergrapher.flove.core.network.GamesRoomDataSource
import com.hypergrapher.flove.core.network.GamesRoomEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

private const val POLL_MILLIS = 10L

/** The game functions on an in-memory [state] and [rounds]; answers are stored on the round like the server does. */
@Suppress("TooManyFunctions") // one per server function
class FakeGamesDataSource : GamesDataSource {
    var state = ExploreState()
    val rounds = linkedMapOf<String, GameRound>()
    val threads = mutableMapOf<String, List<ThreadMessage>>()
    var pastRounds = GameHistory()
    var learned = LearnedSummary()
    var startedRound = "round1"

    /** Every write, in order, in a short form ("answer p1 self x"). */
    val calls: MutableList<String> = CopyOnWriteArrayList()

    /** Waits for a write that starts with [start]; it need not change the screen, so waiting for a state can hang. */
    suspend fun awaitCall(start: String) {
        withContext(Dispatchers.Default) { while (calls.none { it.startsWith(start) }) delay(POLL_MILLIS) }
    }

    /** Every call fails with this until it is cleared. */
    var error: Throwable? = null

    /** Only the write that starts with this text fails, once, with [refusal]. */
    var refuse: String? = null
    var refusal: Throwable = IllegalStateException("FLOVE:INVALID:locked")

    private fun record(call: String) {
        error?.let { throw it }
        if (refuse?.let(call::startsWith) == true) {
            refuse = null
            throw refusal
        }
        calls += call
    }

    private fun read() {
        error?.let { throw it }
    }

    private fun store(
        promptId: String,
        roles: (GameRound) -> List<String>,
        answer: GameAnswer,
    ) {
        val (id, round) = rounds.entries.firstOrNull { it.value.prompt(promptId) != null } ?: return
        val prompts =
            round.prompts.map { p ->
                if (p.id == promptId) p.copy(mine = p.mine + roles(round).associateWith { answer }) else p
            }
        rounds[id] = round.copy(body = round.body.copy(prompts = prompts))
    }

    override suspend fun exploreState(): ExploreState = state.also { read() }

    override suspend fun deckPrompts(deckKey: String): DeckPrompts {
        read()
        return DeckPrompts(state.decks.first { it.key == deckKey }, teasers = listOf(DeckPrompt("Your karaoke move?")))
    }

    override suspend fun setComfort(level: Int): Int {
        record("comfort $level")
        state = state.copy(myComfort = level, comfort = minOf(level, state.comfort))
        return state.comfort
    }

    override suspend fun startRound(
        deckKey: String,
        live: Boolean,
    ): String {
        record("start $deckKey ${if (live) "live" else "async"}")
        return startedRound
    }

    /** While set, a fetched round is on its way: it is read at once and arrives when this completes. */
    @Volatile var onItsWay: CompletableDeferred<Unit>? = null

    @Volatile var roundReads = 0

    override suspend fun round(roundId: String): GameRound {
        read()
        val copy = rounds[roundId] ?: error("FLOVE:NOT_FOUND")
        roundReads++
        onItsWay?.await()
        return copy
    }

    override suspend fun answer(
        promptId: String,
        role: String,
        value: GameValue,
    ) {
        val said = value.option ?: value.n ?: value.who ?: value.text ?: value.consent ?: value.top
        record("answer $promptId $role $said")
        store(promptId, { listOf(role) }, GameAnswer(value))
    }

    override suspend fun pass(
        promptId: String,
        role: String?,
    ) {
        record("pass $promptId" + role?.let { " $it" }.orEmpty())
        store(promptId, { round -> role?.let(::listOf) ?: round.roles }, GameAnswer(passed = true))
    }

    override suspend fun setGrowth(
        roundId: String,
        growth: GrowthWish,
    ) {
        record("growth $roundId ${growth.focusArea} ${growth.wish}")
        rounds[roundId]?.let {
            val stored = (it.body.growth ?: Growth()).copy(mine = growth)
            rounds[roundId] = it.copy(body = it.body.copy(growth = stored))
        }
    }

    override suspend fun startExperiment(
        roundId: String,
        fromUserId: String,
    ) = record("experiment $roundId $fromUserId")

    override suspend fun setExperimentStatus(
        experimentId: String,
        status: String,
    ) {
        record("experiment $experimentId $status")
        learned = learned.copy(experiment = learned.experiment?.copy(status = status))
    }

    override suspend fun setPauseWord(word: String) {
        record("pause word $word")
        rounds.replaceAll { _, round -> round.copy(body = round.body.copy(pauseWord = word)) }
    }

    override suspend fun learnedSummary(): LearnedSummary = learned.also { read() }

    override suspend fun finishTurn(roundId: String) {
        record("finish $roundId")
        rounds[roundId]?.let {
            rounds[roundId] =
                it.copy(
                    card =
                        it.card.copy(
                            myFinishedAt = Instant.EPOCH,
                            status =
                                if (it.card.partnerFinishedAt !=
                                    null
                                ) {
                                    RoundCard.STATUS_COMPLETE
                                } else {
                                    it.card.status
                                },
                        ),
                )
        }
    }

    override suspend fun markRevealed(roundId: String) = record("revealed $roundId")

    override suspend fun react(
        promptId: String,
        reaction: String?,
    ) = record("react $promptId $reaction")

    override suspend fun nudge(roundId: String) = record("nudge $roundId")

    override suspend fun endRound(roundId: String) = record("end $roundId")

    override suspend fun deleteAnswer(
        promptId: String,
        role: String,
    ) {
        record("delete $promptId $role")
        store(promptId, { listOf(role) }, GameAnswer(deleted = true))
    }

    override suspend fun setAnswerPrivate(
        promptId: String,
        role: String,
        private: Boolean,
    ) = record("private $promptId $role $private")

    override suspend fun history(
        before: Instant?,
        typeKey: String?,
    ): GameHistory {
        read()
        return pastRounds.copy(
            rounds =
                pastRounds.rounds.filter {
                    (typeKey == null || it.typeKey == typeKey) &&
                        (before == null || it.completedAt?.isBefore(before) == true)
                },
        )
    }

    override suspend fun thread(promptId: String): List<ThreadMessage> = threads[promptId].orEmpty().also { read() }

    override suspend fun postMessage(
        promptId: String,
        authorId: String,
        body: String,
    ): ThreadMessage {
        record("post $promptId $body")
        val message = ThreadMessage("m${calls.size}", promptId, authorId, body, Instant.EPOCH)
        threads[promptId] = threads[promptId].orEmpty() + message
        return message
    }

    override suspend fun markThreadRead(promptId: String) = record("read $promptId")
}

/** The couple's room: tests put the partner in it and turn cards. */
class FakeGamesRoomDataSource : GamesRoomDataSource {
    val places = MutableStateFlow<List<GamePlace>>(emptyList())
    val partnerFlips = MutableSharedFlow<CardFlip>(extraBufferCapacity = 4)

    /** What I showed and sent. */
    val shown = mutableListOf<GamePlace>()
    val sent = mutableListOf<CardFlip>()
    var open = 0
        private set

    override fun room(
        coupleId: String,
        place: Flow<GamePlace>,
        flips: Flow<CardFlip>,
    ): Flow<GamesRoomEvent> =
        channelFlow {
            // listening starts before the room counts as open, so nothing a test sends then is lost
            launch(start = CoroutineStart.UNDISPATCHED) { place.collect { shown += it } }
            launch(start = CoroutineStart.UNDISPATCHED) { flips.collect { sent += it } }
            launch(start = CoroutineStart.UNDISPATCHED) { places.collect { send(GamesRoomEvent.Present(it)) } }
            launch(start = CoroutineStart.UNDISPATCHED) { partnerFlips.collect { send(GamesRoomEvent.Flip(it)) } }
            open++
            try {
                awaitCancellation()
            } finally {
                open--
            }
        }
}

/** The app is in front unless a test says otherwise. */
class FakeForeground(
    initially: Boolean = true,
) : ForegroundState {
    override val isForeground = MutableStateFlow(initially)
}
