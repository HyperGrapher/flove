package com.hypergrapher.flove.feature.devtools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.DevPartnerRepository
import com.hypergrapher.flove.core.data.PushRepository
import com.hypergrapher.flove.core.data.SessionRepository
import com.hypergrapher.flove.core.model.DevPartnerActions
import com.hypergrapher.flove.core.model.DevPartnerStatus
import com.hypergrapher.flove.core.model.SessionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The line under the buttons: what the last press did. */
sealed interface TestPartnerMessage {
    data object Created : TestPartnerMessage

    data object Removed : TestPartnerMessage

    /** One action ran; [result] is the server's word (`ok`, `nothing_pending`, ...). */
    data class Acted(
        val action: String,
        val result: String,
    ) : TestPartnerMessage

    data class Everything(
        val count: Int,
    ) : TestPartnerMessage

    data object NewDaySent : TestPartnerMessage

    data object NewDayAlreadySent : TestPartnerMessage

    data class Failed(
        val error: FloveError,
    ) : TestPartnerMessage
}

data class TestPartnerUiState(
    /** The server accepted this account as a tester (the screen and its button show only then). */
    val isTester: Boolean = false,
    val status: DevPartnerStatus? = null,
    val busy: Boolean = false,
    val confirmRemove: Boolean = false,
    val message: TestPartnerMessage? = null,
)

@HiltViewModel
class TestPartnerViewModel
    @Inject
    constructor(
        private val repository: DevPartnerRepository,
        session: SessionRepository,
        private val push: PushRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(TestPartnerUiState())
        val state: StateFlow<TestPartnerUiState> = _state

        init {
            viewModelScope.launch {
                session.state.collectLatest { s ->
                    if (s is SessionState.SignedIn) refresh() else _state.value = TestPartnerUiState()
                }
            }
        }

        /** Asks the server who I am; a refusal means "not a tester" and hides everything. */
        fun refresh() {
            viewModelScope.launch { load() }
        }

        private suspend fun load() {
            when (val result = repository.status()) {
                is Outcome.Success -> {
                    _state.update { it.copy(isTester = true, status = result.value) }
                }

                is Outcome.Failure -> {
                    // Forbidden: not a tester. Anything else (offline): keep what we knew, try again on the next open.
                    if (result.error == FloveError.Forbidden) _state.value = TestPartnerUiState()
                }
            }
        }

        fun create() = run { repository.create().toMessage { TestPartnerMessage.Created } }

        fun remove() {
            _state.update { it.copy(confirmRemove = false) }
            run { repository.remove().toMessage { TestPartnerMessage.Removed } }
        }

        /** Runs one bot action. Adding a memory also uploads its sample photo, which only the phone can do. */
        fun act(action: String) =
            run {
                val result = if (action == DevPartnerActions.AddMemory.id) repository.addMemory() else repository.act(action)
                result.toMessage { TestPartnerMessage.Acted(it.action, it.result) }
            }

        fun doEverything() = run { repository.doEverything().toMessage { TestPartnerMessage.Everything(it.size) } }

        /** Today's "New questions are here" push to both partners now (the same push the daily job sends). */
        fun newDayPush() =
            run {
                push.devNewDayNow().toMessage { sent ->
                    if (sent) TestPartnerMessage.NewDaySent else TestPartnerMessage.NewDayAlreadySent
                }
            }

        fun askRemove() = _state.update { it.copy(confirmRemove = true) }

        fun cancelRemove() = _state.update { it.copy(confirmRemove = false) }

        fun dismissMessage() = _state.update { it.copy(message = null) }

        private inline fun <T> Outcome<T>.toMessage(success: (T) -> TestPartnerMessage): TestPartnerMessage =
            when (this) {
                is Outcome.Success -> success(value)
                is Outcome.Failure -> TestPartnerMessage.Failed(error)
            }

        private fun run(block: suspend () -> TestPartnerMessage) {
            if (_state.value.busy) return
            _state.update { it.copy(busy = true, message = null) }
            viewModelScope.launch {
                val message = block()
                load()
                _state.update { it.copy(busy = false, message = message) }
            }
        }
    }
