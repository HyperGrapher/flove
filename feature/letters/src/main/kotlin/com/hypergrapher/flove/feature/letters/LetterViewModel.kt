package com.hypergrapher.flove.feature.letters

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.LettersRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.letters.Letter
import com.hypergrapher.flove.core.model.letters.LetterBody
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * What the letter view shows. The text and photo are fetched only once the letter is opened: a delivered letter keeps
 * its envelope shut until [LetterViewModel.onOpen]. [envelopeOpen] drives the flap animation.
 */
data class LetterViewUiState(
    val loaded: Boolean = false,
    val letter: Letter? = null,
    val myId: String? = null,
    val partnerName: String = "",
    val envelopeOpen: Boolean = false,
    val opening: Boolean = false,
    val openFailed: Boolean = false,
    val body: LetterBody? = null,
    val photoUrl: String? = null,
    val loadFailed: Boolean = false,
    val messages: List<ThreadMessage> = emptyList(),
    val draft: String = "",
    val sending: Boolean = false,
    val sendFailed: Boolean = false,
    val now: Instant = Instant.EPOCH,
)

/** The state of one letter, the open action, and its thread. */
@HiltViewModel(assistedFactory = LetterViewModel.Factory::class)
class LetterViewModel
    @AssistedInject
    constructor(
        @Assisted private val letterId: String,
        private val letters: LettersRepository,
        profiles: ProfileRepository,
        private val signed: SignedUrls,
        private val clock: Clock,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(letterId: String): LetterViewModel
        }

        private val page = MutableStateFlow(Page())

        private val letter: Flow<Letter?> =
            letters.letters.map { all -> all.firstOrNull { it.id == letterId } }.distinctUntilChanged()

        private val minutes: Flow<Instant> =
            flow {
                while (true) {
                    emit(clock.now())
                    delay(TICK_MILLIS)
                }
            }

        private val people: Flow<Pair<String?, String>> =
            combine(profiles.observeMe(), profiles.observePartner()) { me, partner ->
                me?.id to partner?.displayName.orEmpty()
            }

        val state: StateFlow<LetterViewUiState> =
            combine(letter, letters.loaded, people, page, minutes) { current, loaded, who, p, now ->
                LetterViewUiState(
                    loaded = loaded,
                    letter = current,
                    myId = who.first,
                    partnerName = who.second,
                    envelopeOpen = p.envelopeOpen || current?.isOpened == true,
                    opening = p.opening,
                    openFailed = p.openFailed,
                    body = p.body,
                    photoUrl = p.photoUrl,
                    loadFailed = p.loadFailed,
                    messages = p.messages,
                    draft = p.draft,
                    sending = p.sending,
                    sendFailed = p.sendFailed,
                    now = now,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LetterViewUiState())

        init {
            // A letter that is already opened (on entry, or after the open below) loads its text and thread once.
            viewModelScope.launch {
                letter.map { it?.isOpened == true }.distinctUntilChanged().collect { opened ->
                    if (opened) loadContent()
                }
            }
        }

        /** Refreshes the list, so a letter that became due while the app was closed shows as ready. */
        fun onStart() {
            viewModelScope.launch { letters.refresh() }
        }

        /** Opens a ready letter: the flap turns over at once, the server marks it opened, then the text loads. */
        fun onOpen() {
            val current = page.value
            if (current.envelopeOpen || current.opening) return
            page.update { it.copy(envelopeOpen = true, opening = true, openFailed = false) }
            viewModelScope.launch {
                when (letters.open(letterId)) {
                    is Outcome.Success -> {
                        page.update { it.copy(opening = false) }
                        loadContent()
                    }

                    is Outcome.Failure -> {
                        page.update { it.copy(envelopeOpen = false, opening = false, openFailed = true) }
                    }
                }
            }
        }

        /** Tries the text, photo and thread again after a failed load. */
        fun retry() {
            page.update { it.copy(loadFailed = false) }
            viewModelScope.launch { loadContent() }
        }

        fun onDraft(text: String) = page.update { it.copy(draft = text.take(MAX_MESSAGE_LENGTH), sendFailed = false) }

        fun onSend() {
            val current = page.value
            val body = current.draft.trim()
            if (body.isEmpty() || current.sending) return
            page.update { it.copy(sending = true, sendFailed = false) }
            viewModelScope.launch {
                when (val result = letters.postMessage(letterId, body)) {
                    is Outcome.Success -> {
                        page.update { it.copy(sending = false, draft = "", messages = it.messages + result.value) }
                    }

                    is Outcome.Failure -> {
                        page.update { it.copy(sending = false, sendFailed = true) }
                    }
                }
            }
        }

        /** Fetches the text, the photo's link and the thread, once per opened letter (see [retry] after a failure). */
        private suspend fun loadContent() {
            val current = page.value
            if (current.body != null || current.loading) return
            page.update { it.copy(loading = true) }
            val body =
                when (val result = letters.body(letterId)) {
                    is Outcome.Success -> result.value
                    is Outcome.Failure -> null
                }
            val thread = letters.thread(letterId)
            val photo = body?.photoPath?.let { signed.letterPhoto(it) }
            val ok = body != null && thread is Outcome.Success
            if (ok) letters.markRead(letterId)
            page.update {
                it.copy(
                    loading = false,
                    body = body,
                    photoUrl = photo,
                    messages = (thread as? Outcome.Success)?.value ?: it.messages,
                    loadFailed = !ok,
                )
            }
        }

        private data class Page(
            val envelopeOpen: Boolean = false,
            val opening: Boolean = false,
            val openFailed: Boolean = false,
            val loading: Boolean = false,
            val body: LetterBody? = null,
            val photoUrl: String? = null,
            val loadFailed: Boolean = false,
            val messages: List<ThreadMessage> = emptyList(),
            val draft: String = "",
            val sending: Boolean = false,
            val sendFailed: Boolean = false,
        )

        private companion object {
            const val TICK_MILLIS = 60_000L
            const val STOP_TIMEOUT_MILLIS = 5_000L
            const val MAX_MESSAGE_LENGTH = 1_000
        }
    }
