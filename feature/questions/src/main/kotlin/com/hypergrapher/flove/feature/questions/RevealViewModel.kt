package com.hypergrapher.flove.feature.questions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.FeedRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.QuestionsRepository
import com.hypergrapher.flove.core.data.SessionRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.model.Answer
import com.hypergrapher.flove.core.model.AvatarLink
import com.hypergrapher.flove.core.model.DailyItem
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.answersMatch
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RevealUiState(
    val item: DailyItem? = null,
    val myId: String = "",
    val myName: String = "",
    val partnerName: String = "",
    val myAvatar: AvatarLink? = null,
    val partnerAvatar: AvatarLink? = null,
    val mine: Answer? = null,
    val theirs: Answer? = null,
    /** Null for write questions and while one answer is missing. */
    val matched: Boolean? = null,
    val messages: List<ThreadMessage> = emptyList(),
    /**
     * How many messages the conversation had when this page opened, once known. Only messages beyond it scroll the page
     * (review M19 M4).
     */
    val openedWith: Int? = null,
    val draft: String = "",
    val sending: Boolean = false,
    val sendError: FloveError? = null,
    /** Counts up when the match hearts should burst (once per question, ever). */
    val burst: Int = 0,
    /** The server has no such question for my couple (review M08 H3): the screen says so instead of staying blank. */
    val unavailable: Boolean = false,
    /** The question could not be loaded (offline); the screen offers to try again. */
    val loadFailed: Boolean = false,
)

private data class Compose(
    val draft: String = "",
    val sending: Boolean = false,
    val error: FloveError? = null,
    val burst: Int = 0,
    val unavailable: Boolean = false,
    val loadFailed: Boolean = false,
    val openedWith: Int? = null,
)

/** Null for write questions and while one answer is missing. */
private fun matchOf(
    item: DailyItem?,
    mine: Answer?,
    theirs: Answer?,
): Boolean? {
    if (item == null || mine == null || theirs == null) return null
    return if (item.kind.isChoice) answersMatch(item.kind, mine, theirs) else null
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = RevealViewModel.Factory::class)
class RevealViewModel
    @AssistedInject
    constructor(
        @Assisted private val itemId: String,
        private val handle: SavedStateHandle,
        private val questions: QuestionsRepository,
        profiles: ProfileRepository,
        private val session: SessionRepository,
        private val signedUrls: SignedUrls,
        private val feed: FeedRepository,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(itemId: String): RevealViewModel
        }

        // the reply being typed stays in the saved state, so the app being stopped does not lose it (C1)
        private val compose = MutableStateFlow(Compose(draft = handle[KEY_DRAFT] ?: ""))

        private val item: Flow<DailyItem> = questions.observeItem(itemId).filterNotNull()
        private val itemOrNull: Flow<DailyItem?> = questions.observeItem(itemId)

        private fun avatar(path: Flow<String?>) =
            path.distinctUntilChanged().flatMapLatest { p ->
                flow {
                    emit(signedUrls.link(p))
                }
            }

        private val people =
            combine(
                profiles.observeMe(),
                profiles.observePartner(),
                avatar(profiles.observeMe().map { it?.avatarPath }),
                avatar(profiles.observePartner().map { it?.avatarPath }),
            ) { me, partner, myAvatar, partnerAvatar ->
                RevealUiState(
                    myName = me?.displayName.orEmpty(),
                    partnerName = partner?.displayName.orEmpty(),
                    myAvatar = myAvatar,
                    partnerAvatar = partnerAvatar,
                )
            }

        private val answers: Flow<List<Answer>> =
            itemOrNull.flatMapLatest { item ->
                if (item == null) flowOf(emptyList()) else questions.observeAnswers(item.setId, item.questionId)
            }

        val state: StateFlow<RevealUiState> =
            combine(
                itemOrNull,
                people,
                answers,
                questions.observeThread(itemId),
                compose,
            ) { item, people, answers, messages, compose ->
                val myId = (session.state.value as? SessionState.SignedIn)?.userId.orEmpty()
                val mine = answers.firstOrNull { it.userId == myId }
                val theirs = answers.firstOrNull { it.userId != myId }
                people.copy(
                    item = item,
                    myId = myId,
                    mine = mine,
                    theirs = theirs,
                    matched = matchOf(item, mine, theirs),
                    messages = messages,
                    openedWith = compose.openedWith,
                    draft = compose.draft,
                    sending = compose.sending,
                    sendError = compose.error,
                    burst = compose.burst,
                    unavailable = compose.unavailable,
                    loadFailed = compose.loadFailed,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), RevealUiState())

        private val visible = MutableStateFlow(true)

        init {
            viewModelScope.launch {
                // M17: reload and mark messages read only while the screen is on show; coming back catches up.
                visible.collectLatest { shown ->
                    if (shown) {
                        load()
                        // a new answer or message of my partner arrives while the screen is open
                        questions.changes.collect { load() }
                    }
                }
            }
            viewModelScope.launch {
                // the heart burst plays the first time a match is on screen, never again for this question
                state.first { it.matched == true }
                if (questions.claimCelebration(itemId)) compose.update { it.copy(burst = it.burst + 1) }
            }
        }

        private suspend fun load() {
            // review M08 H3: a question this phone never loaded is fetched by id; the server may not know it either
            val ensured = questions.ensureItem(itemId)
            if (ensured is Outcome.Failure) {
                val gone = ensured.error == FloveError.NotFound
                compose.update { it.copy(unavailable = gone, loadFailed = !gone) }
                return
            }
            compose.update { it.copy(unavailable = false, loadFailed = false) }
            val item = questions.observeItem(itemId).filterNotNull().first()
            questions.refreshAnswers(item.setId, item.questionId)
            questions.markAnswersOpened(item.setId)
            if (questions.refreshThread(itemId) is Outcome.Success) rememberOpening()
            questions.markRead(itemId)
            // review M08 M1: the feed rows about this question are read too
            feed.markSubjectRead(itemId)
        }

        /** What was there already is not news: the page stays at the verdict and both answers (review M19 M4). */
        private suspend fun rememberOpening() {
            if (compose.value.openedWith != null) return
            val there = questions.observeThread(itemId).first().size
            compose.update { it.copy(openedWith = it.openedWith ?: there) }
        }

        fun retry() {
            viewModelScope.launch { load() }
        }

        /** The screen reports whether it is STARTED (review M17). */
        fun setVisible(shown: Boolean) {
            visible.value = shown
        }

        fun onDraft(text: String) {
            val draft = text.take(MAX_MESSAGE_LENGTH)
            compose.update { it.copy(draft = draft, error = null) }
            handle[KEY_DRAFT] = draft
        }

        fun onSend() {
            val body = compose.value.draft.trim()
            if (body.isEmpty() || compose.value.sending) return
            // offline at opening: what is on screen now was there before my message
            val there = state.value.messages.size
            compose.update { it.copy(sending = true, error = null, openedWith = it.openedWith ?: there) }
            viewModelScope.launch {
                val result = questions.post(itemId, body)
                compose.update {
                    when (result) {
                        is Outcome.Success -> it.copy(sending = false, draft = "").also { handle[KEY_DRAFT] = "" }
                        is Outcome.Failure -> it.copy(sending = false, error = result.error)
                    }
                }
                if (result is Outcome.Success) feed.markSubjectRead(itemId)
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val MAX_MESSAGE_LENGTH = 1000
            const val KEY_DRAFT = "draft"
        }
    }
