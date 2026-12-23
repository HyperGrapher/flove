package com.hypergrapher.flove.feature.extras

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.ExtrasRepository
import com.hypergrapher.flove.core.data.FeedRepository
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.designsystem.games.GameReaction
import com.hypergrapher.flove.core.model.Answer
import com.hypergrapher.flove.core.model.games.CheckIn
import com.hypergrapher.flove.core.model.games.CheckInCard
import com.hypergrapher.flove.core.model.games.CheckInRules
import com.hypergrapher.flove.core.model.games.CheckInValue
import com.hypergrapher.flove.core.model.games.ExtrasState
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.ui.games.ThreadUi
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the check-in screen shows. */
enum class CheckInPage { Loading, Failed, Intro, Answer, Waiting, Opened, Reveal }

/** The thread open under one answer. */
data class CheckInThread(
    val cardId: String,
    val ui: ThreadUi = ThreadUi(),
)

data class CheckInUiState(
    val people: GamePeople = GamePeople(),
    val page: CheckInPage = CheckInPage.Loading,
    val checkIn: CheckIn? = null,
    /** What I said, on this phone or already sent. */
    val answers: Map<String, CheckInValue> = emptyMap(),
    /** This week has an experiment, so there is a seventh question. */
    val experiment: Boolean = false,
    val busy: Boolean = false,
    val thread: CheckInThread? = null,
    val notice: ExtrasNotice? = null,
    /** The question to go back to, after a Finish that was refused for it. */
    val missing: String? = null,
) {
    val canFinish: Boolean
        get() = checkIn?.cards.orEmpty().all { it.question.optional || it.question.key in answers }
}

/** The weekly check-in (docs/design/13-explore-games.md §9): answered privately, opened when we are both done. */
@Suppress("TooManyFunctions") // one per tap of the check-in and its threads
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = CheckInViewModel.Factory::class)
class CheckInViewModel
    @AssistedInject
    constructor(
        @Assisted("checkin") checkInId: String?,
        @Assisted("card") private var cardId: String?,
        private val extras: ExtrasRepository,
        private val feed: FeedRepository,
        people: GamePeopleSource,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(
                @Assisted("checkin") checkInId: String?,
                @Assisted("card") cardId: String?,
            ): CheckInViewModel
        }

        private data class Local(
            val id: String? = null,
            val started: Boolean = false,
            /** I tapped "See it side by side", or came for one answer. */
            val seeing: Boolean = false,
            val failed: Boolean = false,
            val busy: Boolean = false,
            val thread: CheckInThread? = null,
            val notice: ExtrasNotice? = null,
            val missing: String? = null,
        )

        /** Words as they are typed, on their way to Room (review M16 L6). */
        private val typed = mutableMapOf<String, CheckInValue?>()
        private var saving: Job? = null

        private val local = MutableStateFlow(Local(id = checkInId, seeing = cardId != null))

        /** The check-in this screen is about; it stays the same when a new week starts while it is open. */
        private val current =
            combine(extras.state, local.map { it.id }.distinctUntilChanged()) { state, id ->
                id ?: state?.let(CheckInRules::current)?.id
            }.distinctUntilChanged()

        private val stored =
            current.flatMapLatest { id ->
                if (id == null) flowOf(null to emptyMap()) else combine(extras.checkIn(id), extras.draft(id), ::Pair)
            }

        val state: StateFlow<CheckInUiState> =
            combine(people.people, extras.state, stored, local) { who, state, (fetched, draft), l ->
                val id = l.id
                val checkIn =
                    (
                        fetched
                            ?: state?.let { s ->
                                if (id ==
                                    null
                                ) {
                                    CheckInRules.current(s)
                                } else {
                                    s.checkIns.find { it.id == id }
                                }
                            }
                    )?.withDeadline(state)
                CheckInUiState(
                    people = who,
                    page = page(state, checkIn, draft, l),
                    checkIn = checkIn,
                    answers = checkIn?.let { CheckInRules.answers(it, draft) }.orEmpty(),
                    experiment = checkIn?.experiment != null || (checkIn == null && state?.experimentWeek == true),
                    busy = l.busy,
                    thread = l.thread,
                    notice = l.notice,
                    missing = l.missing,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), CheckInUiState())

        /** The copy from before the week turned over does not know yet until when it can be finished. */
        private fun CheckIn.withDeadline(state: ExtrasState?): CheckIn =
            copy(lateUntil = lateUntil ?: state?.lateCheckin?.takeIf { it.id == id }?.lateUntil)

        private fun page(
            state: ExtrasState?,
            checkIn: CheckIn?,
            draft: Map<String, CheckInValue?>,
            l: Local,
        ): CheckInPage =
            when {
                checkIn == null && (state == null || l.id != null) -> {
                    if (l.failed) CheckInPage.Failed else CheckInPage.Loading
                }

                checkIn == null -> {
                    CheckInPage.Intro
                }

                checkIn.open -> {
                    if (checkIn.revealed || l.seeing) CheckInPage.Reveal else CheckInPage.Opened
                }

                checkIn.mineDone -> {
                    CheckInPage.Waiting
                }

                l.started || CheckInRules.answers(checkIn, draft).isNotEmpty() -> {
                    CheckInPage.Answer
                }

                else -> {
                    CheckInPage.Intro
                }
            }

        suspend fun whileOnScreen() {
            onRetry()
            try {
                showCurrent()
            } finally {
                // the screen goes: what was typed last must not go with it
                withContext(NonCancellable) { saveWords() }
            }
        }

        private suspend fun showCurrent() {
            current.filterNotNull().collectLatest { id ->
                extras.watchingCheckIn(id) {
                    if (extras.refreshCheckIn(id) is Outcome.Success) openCard()
                    feed.markSubjectRead(id)
                    awaitCancellation()
                }
            }
        }

        fun onRetry() {
            viewModelScope.launch {
                local.update { it.copy(failed = false) }
                val result = extras.refresh()
                local.update { it.copy(failed = result is Outcome.Failure) }
            }
        }

        /** A push about a message opens its thread, once. */
        private fun openCard() {
            cardId?.let(::onThread)
            cardId = null
        }

        /**
         * Gets this week's questions onto the phone; from then on answering needs no internet. Last week's that can still be
         * finished has its questions already.
         */
        fun onStart() {
            val late = state.value.checkIn?.takeIf { it.late }
            if (late != null) {
                local.update { it.copy(id = late.id, started = true) }
                return
            }
            whileBusy {
                when (val result = extras.startCheckIn()) {
                    is Outcome.Success -> local.update { it.copy(id = result.value, started = true) }
                    is Outcome.Failure -> local.update { it.copy(notice = result.error.notice()) }
                }
            }
        }

        fun onAnswer(
            question: String,
            value: CheckInValue?,
        ) {
            val id = state.value.checkIn?.id ?: return
            viewModelScope.launch {
                extras.answerCheckIn(id, question, value)
                local.update { it.copy(id = id, started = true) }
            }
        }

        fun onFinish() {
            val id = state.value.checkIn?.id ?: return
            if (!state.value.canFinish) return
            whileBusy {
                saveWords()
                val sent = extras.finishCheckIn(id)
                when ((sent as? Outcome.Failure)?.error) {
                    // that week is over: on to this one
                    FloveError.Expired -> {
                        local.update { it.copy(id = null, started = false, notice = ExtrasNotice.WeekOver) }
                    }

                    is FloveError.Validation -> {
                        backToMissing(id)
                    }

                    else -> {
                        note(sent)
                    }
                }
            }
        }

        /** The questions were fetched again: which one is it that has no answer? */
        private suspend fun backToMissing(id: String) {
            val missing =
                extras.checkIn(id).first()?.let { checkIn ->
                    CheckInRules.firstMissing(checkIn, CheckInRules.answers(checkIn, extras.draft(id).first()))
                }
            val notice = if (missing == null) ExtrasNotice.Failed else ExtrasNotice.Questions
            local.update { it.copy(notice = notice, missing = missing) }
        }

        /** Every key press comes here; Room hears of it once the typing pauses, or at Finish, or when the screen goes. */
        fun onWords(
            question: String,
            text: String,
        ) {
            typed[question] = text.trim().takeIf(String::isNotEmpty)?.let { CheckInValue(text = it) }
            saving?.cancel()
            saving =
                viewModelScope.launch {
                    delay(WORDS_PAUSE_MILLIS)
                    withContext(NonCancellable) { saveWords() }
                }
        }

        private suspend fun saveWords() {
            val id = state.value.checkIn?.id ?: return
            while (typed.isNotEmpty()) {
                val (question, value) = typed.entries.first().toPair()
                typed.remove(question)
                extras.answerCheckIn(id, question, value)
            }
            local.update {
                if (it.id == null &&
                    state.value.page == CheckInPage.Answer
                ) {
                    it.copy(id = id, started = true)
                } else {
                    it
                }
            }
        }

        fun onSee() {
            // seen, Explore moves on to this week's; this page stays with the one it opened
            local.update { it.copy(seeing = true, id = state.value.checkIn?.id ?: it.id) }
        }

        /** The answers are in front of me: Explore and the feed stop asking. */
        fun onSeen() {
            val checkIn = state.value.checkIn ?: return
            if (!checkIn.revealed) viewModelScope.launch { extras.markRevealed(checkIn.id) }
        }

        fun onReact(
            card: CheckInCard,
            reaction: GameReaction,
        ) {
            val id = state.value.checkIn?.id ?: return
            viewModelScope.launch {
                note(extras.react(id, card.id, reaction.key.takeIf { it != card.myReaction }))
            }
        }

        fun onOneMoreWeek() {
            val checkIn = state.value.checkIn ?: return
            val experiment = checkIn.experiment ?: return
            whileBusy { note(extras.extendExperiment(checkIn.id, experiment.id)) }
        }

        fun onThread(cardId: String) {
            local.update { it.copy(thread = CheckInThread(cardId)) }
            loadThread()
        }

        fun loadThread() {
            val card = local.value.thread?.cardId ?: return
            viewModelScope.launch {
                val result = extras.thread(card)
                onThreadUi(card) {
                    when (result) {
                        is Outcome.Success -> it.copy(messages = result.value, failed = false)
                        is Outcome.Failure -> it.copy(failed = true)
                    }
                }
                if (result is Outcome.Success) {
                    extras.markThreadRead(card)
                    feed.markSubjectRead(card)
                }
            }
        }

        fun onMessage(text: String) {
            local.value.thread?.let { t -> onThreadUi(t.cardId) { it.copy(draft = text.take(MESSAGE_MAX)) } }
        }

        fun onSend() {
            val id = state.value.checkIn?.id ?: return
            val thread = local.value.thread ?: return
            val text = thread.ui.draft.trim()
            if (text.isEmpty() || thread.ui.sending) return
            onThreadUi(thread.cardId) { it.copy(sending = true, sendFailed = false) }
            viewModelScope.launch {
                val result = extras.post(id, thread.cardId, text)
                onThreadUi(thread.cardId) {
                    when (result) {
                        is Outcome.Success -> {
                            it.copy(messages = it.messages.orEmpty() + result.value, sending = false, draft = "")
                        }

                        is Outcome.Failure -> {
                            it.copy(sending = false, sendFailed = true)
                        }
                    }
                }
            }
        }

        private fun onThreadUi(
            cardId: String,
            change: (ThreadUi) -> ThreadUi,
        ) = local.update { l ->
            val thread = l.thread?.takeIf { it.cardId == cardId } ?: return@update l
            l.copy(thread = thread.copy(ui = change(thread.ui)))
        }

        fun onCloseThread() = local.update { it.copy(thread = null) }

        fun onNoticeShown() = local.update { it.copy(notice = null, missing = null) }

        private fun note(result: Outcome<*>) {
            if (result is Outcome.Failure) local.update { it.copy(notice = result.error.notice()) }
        }

        private fun whileBusy(block: suspend () -> Unit) {
            if (local.value.busy) return
            local.update { it.copy(busy = true) }
            viewModelScope.launch {
                block()
                local.update { it.copy(busy = false) }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
            const val MESSAGE_MAX = 1000
            const val WORDS_PAUSE_MILLIS = 300L
        }
    }
