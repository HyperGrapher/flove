package com.hypergrapher.flove.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.AccountRepository
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.network.FloveBackendConfig
import com.hypergrapher.flove.feature.auth.GoogleIdTokenProvider
import com.hypergrapher.flove.feature.auth.GoogleResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class DeleteStep {
    /** What goes, and the offer to export first. */
    Explain,

    /** Sign in once more. */
    Prove,

    /** The last question. */
    Confirm,
}

data class DeleteUi(
    val step: DeleteStep = DeleteStep.Explain,
    val paired: Boolean = false,
    val email: String = "",
    val hasPassword: Boolean = false,
    val hasGoogle: Boolean = false,
    /** How this account signs in is known. */
    val accountLoaded: Boolean = false,
    val password: String = "",
    val googleBusy: Boolean = false,
    val busy: Boolean = false,
    val googleFailed: Boolean = false,
    val error: FloveError? = null,
)

/** Deletes the account in three steps. The server refuses without a sign-in of the last ten minutes (D-256). */
@HiltViewModel
class DeleteAccountViewModel
    @Inject
    constructor(
        private val account: AccountRepository,
        couples: CoupleRepository,
        private val google: GoogleIdTokenProvider,
        private val config: FloveBackendConfig,
    ) : ViewModel() {
        private val _state = MutableStateFlow(DeleteUi())
        val state: StateFlow<DeleteUi> = _state

        init {
            viewModelScope.launch {
                val paired = couples.observe().first() != null
                _state.update { it.copy(paired = paired) }
            }
        }

        fun toProof() {
            _state.update { it.copy(step = DeleteStep.Prove, error = null) }
            if (!_state.value.accountLoaded) loadAccount()
        }

        fun loadAccount() {
            if (_state.value.busy) return
            _state.update { it.copy(busy = true, error = null) }
            viewModelScope.launch {
                val result = account.info()
                val info = (result as? Outcome.Success)?.value
                _state.update {
                    it.copy(
                        busy = false,
                        accountLoaded = info != null,
                        email = info?.email.orEmpty(),
                        hasPassword = info?.hasPassword == true,
                        hasGoogle = info?.googleId != null,
                        error =
                            if (info !=
                                null
                            ) {
                                null
                            } else {
                                (result as? Outcome.Failure)?.error ?: FloveError.Unauthorized
                            },
                    )
                }
            }
        }

        /** Back one step; false when the page should close. */
        fun back(): Boolean {
            val now = _state.value
            // while the account is being deleted there is no way back
            if (now.busy && now.step == DeleteStep.Confirm) return true
            if (now.step == DeleteStep.Explain) return false
            _state.update { it.copy(step = DeleteStep.entries[it.step.ordinal - 1], password = "", error = null) }
            return true
        }

        fun onPassword(value: String) = _state.update { it.copy(password = value, error = null) }

        fun provePassword() {
            val now = _state.value
            if (now.busy || now.password.isEmpty()) return
            _state.update { it.copy(busy = true, error = null) }
            viewModelScope.launch { proved(account.confirmPassword(now.password)) }
        }

        /** Runs in the screen's scope, like the sign-in: the account picker needs its activity. */
        suspend fun proveGoogle(context: Context) {
            if (_state.value.googleBusy) return
            _state.update { it.copy(googleBusy = true, googleFailed = false, error = null) }
            try {
                when (val result = google.request(context, config.googleWebClientId)) {
                    is GoogleResult.Success -> proved(account.confirmGoogle(result.idToken, result.rawNonce))
                    GoogleResult.Cancelled -> Unit
                    GoogleResult.NoAccount, GoogleResult.Failed -> _state.update { it.copy(googleFailed = true) }
                }
            } finally {
                _state.update { it.copy(googleBusy = false) }
            }
        }

        private fun proved(result: Outcome<Unit>) =
            _state.update {
                when (result) {
                    is Outcome.Success -> it.copy(step = DeleteStep.Confirm, busy = false, password = "")
                    is Outcome.Failure -> it.copy(busy = false, error = result.error)
                }
            }

        fun delete() {
            val now = _state.value
            if (now.busy || now.step != DeleteStep.Confirm) return
            _state.update { it.copy(busy = true, error = null) }
            viewModelScope.launch {
                val error = (account.delete() as? Outcome.Failure)?.error ?: return@launch
                val step = if (error == FloveError.ReauthRequired) DeleteStep.Prove else DeleteStep.Confirm
                _state.update { it.copy(busy = false, step = step, error = error) }
            }
        }
    }
