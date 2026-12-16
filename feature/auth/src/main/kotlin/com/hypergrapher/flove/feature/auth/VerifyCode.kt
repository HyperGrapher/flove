package com.hypergrapher.flove.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.AuthRepository
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.OTP_LENGTH
import com.hypergrapher.flove.core.designsystem.OtpField
import com.hypergrapher.flove.core.network.EmailCodePurpose
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val RESEND_COOLDOWN_SECONDS = 45

data class VerifyCodeState(
    val email: String,
    val recovery: Boolean,
    val code: String = "",
    val loading: Boolean = false,
    val error: FloveError? = null,
    /** Seconds until "Resend" works; 0 = ready. */
    val resendIn: Int = RESEND_COOLDOWN_SECONDS,
    val resentNotice: Boolean = false,
)

sealed interface VerifyCodeEvent {
    data class CodeChanged(
        val value: String,
    ) : VerifyCodeEvent

    data object Submit : VerifyCodeEvent

    data object Resend : VerifyCodeEvent
}

@HiltViewModel(assistedFactory = VerifyCodeViewModel.Factory::class)
class VerifyCodeViewModel
    @AssistedInject
    constructor(
        @Assisted email: String,
        @Assisted recovery: Boolean,
        private val auth: AuthRepository,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(
                email: String,
                recovery: Boolean,
            ): VerifyCodeViewModel
        }

        private val purpose = if (recovery) EmailCodePurpose.Recovery else EmailCodePurpose.SignUp
        private val _state = MutableStateFlow(VerifyCodeState(email, recovery))
        val state: StateFlow<VerifyCodeState> = _state

        init {
            startCooldown()
        }

        fun onEvent(event: VerifyCodeEvent) {
            when (event) {
                is VerifyCodeEvent.CodeChanged -> {
                    val code = event.value.filter(Char::isDigit).take(OTP_LENGTH)
                    _state.update { it.copy(code = code, error = null) }
                    if (code.length == OTP_LENGTH) submit()
                }

                VerifyCodeEvent.Submit -> {
                    submit()
                }

                VerifyCodeEvent.Resend -> {
                    resend()
                }
            }
        }

        private fun submit() {
            val current = _state.value
            if (current.loading || current.code.length != OTP_LENGTH) return
            _state.update { it.copy(loading = true, error = null) }
            viewModelScope.launch {
                when (val result = auth.verifyCode(current.email, current.code, purpose)) {
                    // A correct code signs the user in; routing (or the new-password screen) takes over.
                    is Outcome.Success -> _state.update { it.copy(loading = false) }

                    is Outcome.Failure -> _state.update { it.copy(loading = false, code = "", error = result.error) }
                }
            }
        }

        private fun resend() {
            val current = _state.value
            if (current.resendIn > 0 || current.loading) return
            _state.update { it.copy(resendIn = RESEND_COOLDOWN_SECONDS, resentNotice = false, error = null) }
            startCooldown()
            viewModelScope.launch {
                val result =
                    if (current.recovery) {
                        auth.sendPasswordResetCode(
                            current.email,
                        )
                    } else {
                        auth.resendSignUpCode(current.email)
                    }
                when (result) {
                    is Outcome.Success -> _state.update { it.copy(resentNotice = true) }
                    is Outcome.Failure -> _state.update { it.copy(error = result.error) }
                }
            }
        }

        private fun startCooldown() {
            viewModelScope.launch {
                while (_state.value.resendIn > 0) {
                    delay(MILLIS_PER_SECOND)
                    _state.update { it.copy(resendIn = it.resendIn - 1) }
                }
            }
        }

        private companion object {
            const val MILLIS_PER_SECOND = 1_000L
        }
    }

@Composable
fun VerifyCodeScreen(
    state: VerifyCodeState,
    onEvent: (VerifyCodeEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AuthScaffold(
        title = stringResource(R.string.auth_verify_title),
        body = stringResource(R.string.auth_verify_body, state.email),
        onBack = onBack,
        modifier = modifier,
        bottom = {
            FloveButton(
                text = stringResource(R.string.auth_verify_action),
                onClick = { onEvent(VerifyCodeEvent.Submit) },
                modifier = Modifier.fillMaxWidth(),
                loading = state.loading,
                enabled = state.code.length == OTP_LENGTH,
            )
        },
    ) {
        OtpField(
            value = state.code,
            onValueChange = { onEvent(VerifyCodeEvent.CodeChanged(it)) },
            modifier = Modifier.fillMaxWidth(),
            error = state.error != null,
        )
        state.error?.let {
            Text(
                text = stringResource(it.authMessage()),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.error,
            )
        }
        if (state.resentNotice && state.error == null) {
            Text(
                text = stringResource(R.string.auth_verify_resent),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.text2,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloveButton(
                text = stringResource(R.string.auth_verify_wrong_email),
                onClick = onBack,
                variant = FloveButtonVariant.Ghost,
                size = FloveButtonSize.Small,
            )
            if (state.resendIn > 0) {
                Text(
                    text = stringResource(R.string.auth_verify_resend_in, formatCountdown(state.resendIn)),
                    style = FloveTheme.type.small,
                    color = FloveTheme.colors.text3,
                )
            } else {
                FloveButton(
                    text = stringResource(R.string.auth_verify_resend),
                    onClick = { onEvent(VerifyCodeEvent.Resend) },
                    variant = FloveButtonVariant.Ghost,
                    size = FloveButtonSize.Small,
                )
            }
        }
    }
}

private const val SECONDS_PER_MINUTE = 60

/** 45 -> "0:45". */
fun formatCountdown(seconds: Int): String = "%d:%02d".format(seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE)

@Composable
fun VerifyCodeRoute(
    email: String,
    recovery: Boolean,
    onBack: () -> Unit,
    viewModel: VerifyCodeViewModel =
        hiltViewModel<VerifyCodeViewModel, VerifyCodeViewModel.Factory>(
            key = "verify:$email:$recovery",
            creationCallback = { it.create(email, recovery) },
        ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    VerifyCodeScreen(state, viewModel::onEvent, onBack)
}
