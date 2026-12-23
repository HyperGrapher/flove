package com.hypergrapher.flove.feature.games

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.ExtrasRepository
import com.hypergrapher.flove.core.data.FeedRepository
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.data.GamesLive
import com.hypergrapher.flove.core.data.GamesRepository
import com.hypergrapher.flove.core.data.RefusedTurn
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.games.BucketWish
import com.hypergrapher.flove.core.model.games.ExploreState
import com.hypergrapher.flove.core.model.games.ExtrasState
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.GrowthWish
import com.hypergrapher.flove.core.model.games.PendingTurn
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.ui.games.partner
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface RoundSheet {
    /** "Saved. Pick it up any time." [confirmEnd] once End round was tapped. */
    data class Close(
        val confirmEnd: Boolean = false,
    ) : RoundSheet

    data object Comfort : RoundSheet

    data object HowItWorks : RoundSheet

    /** The cards of this round that are open already (Deep Talk, live). */
    data object Opened : RoundSheet

    data class Thread(
        val promptId: String,
        val messages: List<ThreadMessage>? = null,
        val failed: Boolean = false,
        val sending: Boolean = false,
        val sendFailed: Boolean = false,
    ) : RoundSheet

    data class DeleteAnswer(
        val promptId: String,
    ) : RoundSheet

    /** Which of the two wishes becomes the experiment. */
    data object ChooseWish : RoundSheet

    data class Premium(
        val deck: String?,
    ) : RoundSheet
}

enum class RoundNotice { Offline, Failed, Nudged, DeckEmpty, CardWasOpen, AnswersMissing, AnswerNotSaved, NudgedToday }

data class RoundUiState(
    val round: GameRound? = null,
    val page: RoundPage = RoundPage.Loading,
    val people: GamePeople = GamePeople(),
    val explore: ExploreState? = null,
    /** Knows which wishes are planned, on the bucket list or done. */
    val extras: ExtrasState? = null,
    /** The partner has this round open right now. */
    val partnerInRound: Boolean = false,
    val sheet: RoundSheet? = null,
    val notice: RoundNotice? = null,
    /** What is being written or ordered, by card; the check-up's area and wish are under [FOCUS] and [WISH]. */
    val drafts: Map<String, String> = emptyMap(),
    /** What is being written in the open thread. */
    val message: String = "",
    val busy: Boolean = false,
    val comfortFailed: Boolean = false,
    val seen: Set<String> = emptySet(),
) {
    val type: GameType? get() = round?.card?.type

    /** My top three as I am picking them, or as I left them. */
    fun picks(prompt: RoundPrompt): List<String> =
        drafts[prompt.id]?.split(',')?.filter { it.isNotEmpty() }
            ?: prompt.mine[RoundPrompt.ROLE_SELF]
                ?.value
                ?.top
                .orEmpty()

    val focus: String? get() =
        drafts[FOCUS] ?: round
            ?.body
            ?.growth
            ?.mine
            ?.focusArea
    val wish: String get() =
        drafts[WISH] ?: round
            ?.body
            ?.growth
            ?.mine
            ?.wish
            .orEmpty()

    companion object {
        const val FOCUS = "focus"
        const val WISH = "wish"
        const val MAX_WISH = 200
    }
}

sealed interface RoundNav {
    data object Close : RoundNav

    data class Round(
        val roundId: String,
    ) : RoundNav
}

/** One round, from the first card to its results (docs/design/13-explore-games.md §7). */
@Suppress("TooManyFunctions") // one per tap of the round; the rules are in RoundPages
@HiltViewModel(assistedFactory = RoundViewModel.Factory::class)
class RoundViewModel
    @AssistedInject
    constructor(
        @Assisted("round") private val roundId: String,
        @Assisted("prompt") private val promptId: String?,
        private val saved: SavedStateHandle,
        private val games: GamesRepository,
        private val live: GamesLive,
        private val feed: FeedRepository,
        private val extras: ExtrasRepository,
        people: GamePeopleSource,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(
                @Assisted("round") roundId: String,
                @Assisted("prompt") promptId: String?,
            ): RoundViewModel
        }

        private data class Local(
            /** Null until the round was loaded once. */
            val place: RoundPlace? = null,
            val failed: Boolean = false,
            val gone: Boolean = false,
            /** A finished round outside the free history. */
            val locked: Boolean = false,
            val sheet: RoundSheet? = null,
            val notice: RoundNotice? = null,
            val drafts: Map<String, String> = emptyMap(),
            val message: String = "",
            val busy: Boolean = false,
            val comfortFailed: Boolean = false,
        )

        private val local = MutableStateFlow(Local(drafts = restoredDrafts(), message = saved[KEY_MESSAGE] ?: ""))
        private val navigation = Channel<RoundNav>(Channel.BUFFERED)
        val nav: Flow<RoundNav> = navigation.receiveAsFlow()

        private val inRound = live.partner.map { it?.roundId == roundId }.distinctUntilChanged()
        private val round = games.observeRound(roundId)

        val state: StateFlow<RoundUiState> =
            combine(
                round,
                people.people,
                combine(inRound, games.explore, extras.state, ::Triple),
                local,
            ) { r, who, (here, explore, more), l ->
                RoundUiState(
                    round = r,
                    page = pageOf(r, l),
                    people = who,
                    explore = explore,
                    extras = more,
                    partnerInRound = here,
                    sheet = l.sheet,
                    notice = l.notice,
                    drafts = l.drafts,
                    message = l.message,
                    busy = l.busy,
                    comfortFailed = l.comfortFailed,
                    seen = l.place?.seen.orEmpty(),
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), RoundUiState())

        private var opening: Job? = null
        private var stepping: Job? = null
        private var onScreen = false
        private var markedRevealed = false

        init {
            viewModelScope.launch {
                // one collector for both: the place is known before anything looks at the round, or it is never marked
                round.filterNotNull().collect {
                    if (local.value.place == null) open(it)
                    onRoundChanged(it)
                }
            }
            viewModelScope.launch {
                // where I am survives the app being closed by the system (review M14 M5)
                local
                    .map { it.place }
                    .filterNotNull()
                    .distinctUntilChanged()
                    .collect { saved[KEY_PLACE] = it }
            }
            viewModelScope.launch {
                games.refused.collect { all -> all.filter { it.roundId == roundId }.forEach { onRefused(it) } }
            }
            viewModelScope.launch {
                live.flips.collect { if (it.roundId == roundId) turnOver(it.promptId) }
            }
        }

        /** An answer, pass or Finish the server did not take (review M14 H1). */
        private suspend fun onRefused(turn: RefusedTurn) {
            val open = turn.promptId?.let { current()?.prompt(it)?.open } == true
            val notice =
                when {
                    turn.action == PendingTurn.Action.Finish && turn.reason == FloveError.Validation("unanswered") -> {
                        RoundNotice.AnswersMissing
                    }

                    turn.action != PendingTurn.Action.Finish && open -> {
                        RoundNotice.CardWasOpen
                    }

                    else -> {
                        RoundNotice.AnswerNotSaved
                    }
                }
            // a refused Finish puts my turn back: the reason stands where I am again
            local.update { it.copy(notice = notice) }
            games.refusalShown(turn)
        }

        private fun open(first: GameRound) {
            local.update { it.copy(place = saved.get<RoundPlace>(KEY_PLACE) ?: RoundPages.start(first)) }
            if (promptId != null && first.prompt(promptId)?.open == true) onThread(promptId)
        }

        private fun pageOf(
            round: GameRound?,
            local: Local,
        ): RoundPage =
            when {
                local.gone -> RoundPage.Gone
                local.locked -> RoundPage.Locked
                round != null && local.place != null -> RoundPages.page(round, local.place)
                local.failed -> RoundPage.Failed
                else -> RoundPage.Loading
            }

        /** Runs while the screen is on: the round is kept fresh and the partner sees me in it. */
        suspend fun whileOnScreen(): Unit =
            coroutineScope {
                onScreen = true
                try {
                    launch { load() }
                    launch { refreshWishes() }
                    games.watching(roundId) { live.stay(roundId) }
                } finally {
                    onScreen = false
                }
            }

        /** Only the results of these two say what became of a wish (review M16 M2). */
        private suspend fun refreshWishes() {
            round.first { it != null && it.card.complete && it.card.type in WISHES }
            extras.refresh()
        }

        private suspend fun load() {
            local.update { it.copy(failed = false, locked = false) }
            when (val result = games.refreshRound(roundId)) {
                is Outcome.Success -> {
                    current()?.let(::onRoundChanged)
                    feed.markSubjectRead(roundId)
                }

                is Outcome.Failure -> {
                    local.update {
                        it.copy(
                            failed = true,
                            gone = result.error == FloveError.NotFound,
                            locked = result.error == FloveError.PremiumRequired,
                        )
                    }
                }
            }
        }

        fun onRetry() {
            viewModelScope.launch { load() }
        }

        /** Something we both want goes on our bucket list; the card then says so. */
        fun onBucket(wish: BucketWish) {
            viewModelScope.launch {
                val result = extras.addToBucket(wish.title, wish.source, wish.key)
                if (result is Outcome.Failure) {
                    val offline = result.error == FloveError.Network
                    local.update { it.copy(notice = if (offline) RoundNotice.Offline else RoundNotice.Failed) }
                }
            }
        }

        /** A card I am looking at opened: it turns over on both phones. A finished round is marked as revealed. */
        private fun onRoundChanged(round: GameRound) {
            val place = local.value.place ?: return
            markRevealed(round, place)
            val card = place.card?.let(round.prompts::getOrNull)
            val turns = card != null && card.open && card.id !in place.seen
            if (turns && opening?.isActive != true) {
                opening =
                    viewModelScope.launch {
                        if (round.card.live) {
                            live.flip(roundId, card.id)
                            delay(FLIP_TRAVEL_MILLIS) // the signal needs about this long to reach the other phone
                        }
                        turnOver(card.id)
                    }
            }
            val thread = local.value.sheet as? RoundSheet.Thread ?: return
            val count = round.prompt(thread.promptId)?.messages ?: 0
            if (thread.messages != null && count > thread.messages.size) loadThread(thread.promptId)
        }

        private fun markRevealed(
            round: GameRound,
            place: RoundPlace,
        ) {
            val watched = onScreen && !place.past && round.card.complete
            if (markedRevealed || !watched) return
            markedRevealed = true
            viewModelScope.launch {
                if (games.markRevealed(roundId) is Outcome.Failure) markedRevealed = false
            }
        }

        private fun turnOver(promptId: String) = move { it.copy(seen = it.seen + promptId) }

        private fun move(change: (RoundPlace) -> RoundPlace) =
            local.update { l -> l.place?.let { l.copy(place = change(it)) } ?: l }

        private suspend fun current(): GameRound? = round.first()

        // --- Answering

        /** Saves an answer. One-tap games go on by themselves; the others wait for [onNext]. */
        fun onAnswer(
            value: GameValue,
            goOn: Boolean,
        ) {
            val page = state.value.page as? RoundPage.Play ?: return
            if (stepping?.isActive == true) return
            stepping =
                viewModelScope.launch {
                    val prompt = current()?.prompts?.getOrNull(page.index) ?: return@launch
                    games.answer(roundId, prompt.id, page.role, value)
                    // the card opened while I was writing: I stay, so what I typed is still in front of me (H1)
                    val now = current()?.prompt(prompt.id)
                    val kept = value.text != null && now?.open == true && now.mine[page.role]?.value?.text != value.text
                    if (goOn && !kept) {
                        delay(PICK_SHOWN_MILLIS)
                        step()
                    }
                }
        }

        fun onNext() {
            if (stepping?.isActive == true) return
            stepping = viewModelScope.launch { step() }
        }

        fun onPass() {
            val page = state.value.page as? RoundPage.Play ?: return
            if (stepping?.isActive == true) return
            stepping =
                viewModelScope.launch {
                    val prompt = current()?.prompts?.getOrNull(page.index) ?: return@launch
                    // on the guess, only the guess is passed: the answer I gave about myself stays (review M14 M2)
                    val guessOnly =
                        page.role == RoundPrompt.ROLE_GUESS && prompt.mine[RoundPrompt.ROLE_SELF]?.value != null
                    games.pass(roundId, prompt.id, page.role.takeIf { guessOnly })
                    step()
                }
        }

        fun onRank(
            promptId: String,
            key: String,
        ) {
            val now = state.value
            val prompt = now.round?.prompt(promptId) ?: return
            val picks = now.picks(prompt)
            val next = if (key in picks) picks - key else (picks + key).take(TOP_PICKS)
            onDraft(promptId, next.joinToString(","))
            if (next.size == TOP_PICKS) onAnswer(GameValue(top = next), goOn = false)
        }

        // --- The check-up

        fun onRate(
            promptId: String,
            rating: Int,
        ) {
            viewModelScope.launch { games.answer(roundId, promptId, RoundPrompt.ROLE_SELF, GameValue(n = rating)) }
        }

        /** Leaves the areas out that have no rating yet. */
        fun onPassRest() {
            viewModelScope.launch {
                val round = current() ?: return@launch
                round.prompts.filter { !it.answeredBy(round.roles) }.forEach { games.pass(roundId, it.id) }
                onStage()
            }
        }

        /** The next step of the check-up; the wish is the last one and hands my turn over. */
        fun onStage() {
            val now = state.value
            when (local.value.place?.stage) {
                CheckUpStage.Rate -> {
                    move { it.copy(stage = CheckUpStage.Pick) }
                }

                CheckUpStage.Pick -> {
                    if (now.focus != null) move { it.copy(stage = CheckUpStage.Wish) }
                }

                CheckUpStage.Wish -> {
                    val focus = now.focus
                    val wish = now.wish.trim()
                    if (focus == null || wish.isEmpty()) return
                    viewModelScope.launch {
                        games.setGrowth(roundId, GrowthWish(focus, wish))
                        games.finish(roundId)
                    }
                }

                null -> {
                    Unit
                }
            }
        }

        fun onExperiment(userId: String) {
            if (local.value.busy) return
            local.update { it.copy(busy = true) }
            viewModelScope.launch {
                val result = games.startExperiment(roundId, userId)
                local.update { it.copy(busy = false, sheet = null, notice = noticeOf(result)) }
                // the results show the week that just began
                if (result is Outcome.Success) move { it.copy(results = true) }
            }
        }

        fun onPauseWord(word: String) {
            viewModelScope.launch { report(games.setPauseWord(roundId, word)) }
        }

        private suspend fun step() {
            val round = current() ?: return
            val index = local.value.place?.index ?: return
            val here = live.partner.value?.roundId == roundId
            val open = round.prompts[index].open
            // live, the card turns in front of us; alone, only a card that is open already is worth a stop
            val showCard = round.card.perPrompt && (open || (round.card.live && here))
            move { RoundPages.afterAnswer(round, it, showCard) }
            onRoundChanged(round)
            finishLive(round)
        }

        /** A live turn ends with its last card; nobody is asked to hand in answers the other has seen. */
        private suspend fun finishLive(round: GameRound) {
            val place = local.value.place ?: return
            val answered = place.index == null && place.card == null
            if (round.card.live && answered && round.card.myFinishedAt == null) {
                games.finish(roundId)
            }
        }

        fun onBackStep(): Boolean {
            val round = state.value.round
            val place = local.value.place
            val page = state.value.page
            val playing = page is RoundPage.Play || page == RoundPage.Ready || page is RoundPage.CheckUp
            if (round == null || place == null || !playing) return false
            val before = RoundPages.previous(round, place)
            if (before != null) local.update { it.copy(place = before) }
            return before != null
        }

        fun onDraft(
            promptId: String,
            text: String,
        ) {
            val drafts = local.value.drafts + (promptId to text.take(MAX_ANSWER))
            local.update { it.copy(drafts = drafts) }
            saved[KEY_DRAFTS] = HashMap(drafts)
        }

        private fun restoredDrafts(): Map<String, String> = saved.get<HashMap<String, String>>(KEY_DRAFTS).orEmpty()

        fun onShare(promptId: String) {
            val text =
                local.value.drafts[promptId]
                    ?.trim()
                    .orEmpty()
            if (text.isNotEmpty()) onAnswer(GameValue(text = text), goOn = true)
        }

        fun onFinish() {
            viewModelScope.launch { games.finish(roundId) }
        }

        // --- Reveal

        /** The next card after one that opened on its own, or the next one of the reveal. */
        fun onNextCard() {
            if (stepping?.isActive == true) return
            stepping =
                viewModelScope.launch {
                    val round = current() ?: return@launch
                    move { place ->
                        when {
                            place.card != null && round.card.complete -> RoundPages.nextReveal(round, place, from = 0)
                            place.card != null -> RoundPages.next(round, place)
                            else -> RoundPages.nextReveal(round, RoundPages.beginReveal(round, place))
                        }
                    }
                    finishLive(round)
                }
        }

        fun onFlip(promptId: String) {
            val round = state.value.round ?: return
            move { RoundPages.beginReveal(round, it) }
            turnOver(promptId)
        }

        fun onSkipToResults() {
            move { it.copy(results = true, card = null) }
        }

        fun onReact(
            promptId: String,
            reaction: String,
        ) {
            val now =
                state.value.round
                    ?.prompt(promptId)
                    ?.myReaction
            viewModelScope.launch { report(games.react(roundId, promptId, reaction.takeIf { it != now })) }
        }

        fun onNudge() {
            viewModelScope.launch {
                val result = games.nudge(roundId)
                local.update {
                    it.copy(notice = if (result is Outcome.Success) RoundNotice.Nudged else noticeOf(result))
                }
            }
        }

        // --- Own answers

        fun onKeepPrivate(
            prompt: RoundPrompt,
            private: Boolean,
        ) {
            viewModelScope.launch {
                prompt.mine.filterValues { it.value != null }.keys.forEach { role ->
                    report(games.setAnswerPrivate(roundId, prompt.id, role, private))
                }
            }
        }

        fun onDeleteConfirmed(prompt: RoundPrompt) {
            onCloseSheet()
            viewModelScope.launch {
                prompt.mine.filterValues { it.value != null }.keys.forEach { role ->
                    report(games.deleteAnswer(roundId, prompt.id, role))
                }
            }
        }

        // --- Sheets and threads

        fun onSheet(sheet: RoundSheet) = local.update { it.copy(sheet = sheet, comfortFailed = false) }

        fun onCloseSheet() = local.update { it.copy(sheet = null) }

        fun onNoticeShown() = local.update { it.copy(notice = null) }

        fun onPickComfort(level: Int) {
            viewModelScope.launch {
                val result = games.setComfort(level)
                local.update { it.copy(comfortFailed = result is Outcome.Failure) }
            }
        }

        fun onThread(promptId: String) {
            onSheet(RoundSheet.Thread(promptId))
            loadThread(promptId)
        }

        private fun thread(
            promptId: String,
            change: (RoundSheet.Thread) -> RoundSheet.Thread,
        ) = local.update { l ->
            val sheet = l.sheet as? RoundSheet.Thread
            if (sheet?.promptId == promptId) l.copy(sheet = change(sheet)) else l
        }

        fun loadThread(promptId: String) {
            viewModelScope.launch {
                thread(promptId) { it.copy(failed = false) }
                when (val result = games.thread(promptId)) {
                    is Outcome.Success -> {
                        thread(promptId) { it.copy(messages = result.value) }
                        games.markThreadRead(promptId)
                        feed.markSubjectRead(promptId)
                    }

                    is Outcome.Failure -> {
                        thread(promptId) { it.copy(failed = it.messages == null) }
                    }
                }
            }
        }

        fun onMessage(text: String) {
            val message = text.take(MAX_MESSAGE)
            local.update { it.copy(message = message) }
            saved[KEY_MESSAGE] = message
        }

        fun onSend() {
            val sheet = local.value.sheet as? RoundSheet.Thread ?: return
            val body = local.value.message.trim()
            if (body.isEmpty() || sheet.sending) return
            thread(sheet.promptId) { it.copy(sending = true, sendFailed = false) }
            viewModelScope.launch {
                when (val result = games.post(roundId, sheet.promptId, body)) {
                    is Outcome.Success -> {
                        onMessage("")
                        thread(sheet.promptId) {
                            val all = (it.messages.orEmpty() + result.value).distinctBy(ThreadMessage::id)
                            it.copy(sending = false, messages = all)
                        }
                    }

                    is Outcome.Failure -> {
                        thread(sheet.promptId) { it.copy(sending = false, sendFailed = true) }
                    }
                }
            }
        }

        // --- Leaving and going on

        fun onEndRound() {
            if (local.value.busy) return
            local.update { it.copy(busy = true) }
            viewModelScope.launch {
                val result = games.end(roundId)
                local.update { it.copy(busy = false, sheet = null, notice = noticeOf(result)) }
                if (result is Outcome.Success) navigation.send(RoundNav.Close)
            }
        }

        /** The same deck again, with prompts we have not had. */
        fun onPlayAgain() {
            val card = state.value.round?.card ?: return
            if (local.value.busy) return
            local.update { it.copy(busy = true) }
            viewModelScope.launch {
                val result = games.start(card.deck, live = false)
                local.update { it.copy(busy = false) }
                when (result) {
                    is Outcome.Success -> navigation.send(RoundNav.Round(result.value))
                    is Outcome.Failure -> onStartFailed(result.error, card.title)
                }
            }
        }

        private fun onStartFailed(
            error: FloveError,
            deck: String,
        ) {
            if (error is FloveError.PremiumRequired) return onSheet(RoundSheet.Premium(deck))
            if (error is FloveError.LimitReached) return onSheet(RoundSheet.Premium(null))
            local.update { it.copy(notice = noticeOf(Outcome.Failure(error))) }
        }

        private fun report(result: Outcome<Unit>) {
            noticeOf(result)?.let { notice -> local.update { it.copy(notice = notice) } }
        }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
            const val PICK_SHOWN_MILLIS = 420L
            const val FLIP_TRAVEL_MILLIS = 400L
            const val MAX_ANSWER = 500
            const val MAX_MESSAGE = 1000
            const val TOP_PICKS = 3
            const val KEY_DRAFTS = "drafts"
            const val KEY_MESSAGE = "message"
            const val KEY_PLACE = "place"
            val WISHES = setOf(GameType.WishList, GameType.SamePage)
        }
    }

internal fun noticeOf(result: Outcome<*>): RoundNotice? =
    when ((result as? Outcome.Failure)?.error) {
        null -> null
        FloveError.Network -> RoundNotice.Offline
        FloveError.LimitReached("nudge") -> RoundNotice.NudgedToday
        FloveError.Validation("deck_empty") -> RoundNotice.DeckEmpty
        else -> RoundNotice.Failed
    }
