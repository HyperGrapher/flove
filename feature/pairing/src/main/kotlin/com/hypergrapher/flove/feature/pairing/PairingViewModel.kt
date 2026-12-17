package com.hypergrapher.flove.feature.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.PairingRepository
import com.hypergrapher.flove.core.data.SessionRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.model.AvatarLink
import com.hypergrapher.flove.core.model.Invite
import com.hypergrapher.flove.core.model.InviteCodes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import javax.inject.Inject

/** My own code: loading, ready (with the hours it stays valid) or failed. */
sealed interface InviteUi {
    data object Loading : InviteUi

    data class Ready(
        val code: String,
        val hoursLeft: Int,
    ) : InviteUi

    data class Failed(
        val error: FloveError,
    ) : InviteUi
}

/** Whose code was typed, for the "Pair with Deniz?" sheet. */
data class PreviewUi(
    val displayName: String,
    val avatar: AvatarLink?,
)

data class PairingUiState(
    val invite: InviteUi = InviteUi.Loading,
    val entered: String = "",
    val lookingUp: Boolean = false,
    val entryError: FloveError? = null,
    val preview: PreviewUi? = null,
    val accepting: Boolean = false,
)

@HiltViewModel
class PairingViewModel
    @Inject
    constructor(
        private val pairing: PairingRepository,
        private val session: SessionRepository,
        private val signedUrls: SignedUrls,
        private val clock: Clock,
    ) : ViewModel() {
        private val _state = MutableStateFlow(PairingUiState())
        val state: StateFlow<PairingUiState> = _state
        private var lookup: Job? = null

        init {
            loadInvite()
            // A tapped invite link leaves its code behind; it fills the boxes as soon as we are here.
            viewModelScope.launch { pairing.pendingInviteCode.filterNotNull().collect { onCodeChange(it) } }
        }

        fun loadInvite() {
            _state.update { it.copy(invite = InviteUi.Loading) }
            viewModelScope.launch {
                val ui =
                    when (val result = pairing.myInvite()) {
                        is Outcome.Success -> result.value.toUi()
                        is Outcome.Failure -> InviteUi.Failed(result.error)
                    }
                _state.update { it.copy(invite = ui) }
            }
        }

        private fun Invite.toUi(): InviteUi {
            val hours = Duration.between(clock.now(), expiresAt).toHours().toInt()
            return InviteUi.Ready(code, hours.coerceAtLeast(1))
        }

        fun onCodeChange(raw: String) {
            val code = InviteCodes.normalize(raw)
            lookup?.cancel()
            _state.update { it.copy(entered = code, entryError = null, preview = null, lookingUp = false) }
            if (InviteCodes.isComplete(code)) lookUp(code)
        }

        private fun lookUp(code: String) {
            _state.update { it.copy(lookingUp = true) }
            lookup =
                viewModelScope.launch {
                    when (val result = pairing.preview(code)) {
                        is Outcome.Success -> {
                            val avatar = signedUrls.link(result.value.avatarPath)
                            _state.update {
                                it.copy(lookingUp = false, preview = PreviewUi(result.value.displayName, avatar))
                            }
                        }

                        is Outcome.Failure -> {
                            _state.update { it.copy(lookingUp = false, entryError = result.error) }
                            pairing.forgetInviteCode()
                        }
                    }
                }
        }

        fun dismissPreview() {
            _state.update { it.copy(preview = null) }
            viewModelScope.launch { pairing.forgetInviteCode() }
        }

        /** Pairs. On success the couple appears in Room and the app's routing leaves this screen by itself. */
        fun accept() {
            val current = _state.value
            if (current.accepting || current.preview == null) return
            _state.update { it.copy(accepting = true) }
            viewModelScope.launch {
                when (val result = pairing.accept(current.entered)) {
                    is Outcome.Success -> {
                        _state.update { it.copy(accepting = false) }
                    }

                    is Outcome.Failure -> {
                        _state.update { it.copy(accepting = false, preview = null, entryError = result.error) }
                    }
                }
            }
        }

        /** Suspends while my partner has not accepted my code; run it while the screen is visible. */
        suspend fun watchForPartner() {
            pairing.awaitPartner().collect()
        }

        fun signOut() {
            viewModelScope.launch { session.signOut() }
        }
    }
