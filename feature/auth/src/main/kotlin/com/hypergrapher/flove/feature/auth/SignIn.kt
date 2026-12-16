package com.hypergrapher.flove.feature.auth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SignInViewModel
    @Inject
    constructor(
        private val auth: AuthRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(CredentialsState())
        val state: StateFlow<CredentialsState> = _state
        private val _effects = Channel<AuthEffect>(Channel.BUFFERED)
        val effects: Flow<AuthEffect> = _effects.receiveAsFlow()

        fun onEvent(event: CredentialsEvent) {
            when (event) {
                is CredentialsEvent.EmailChanged -> {
                    _state.update {
                        it.copy(
                            email = event.value,
                            emailProblem = null,
                            error = null,
                        )
                    }
                }

                is CredentialsEvent.PasswordChanged -> {
                    _state.update {
                        it.copy(password = event.value, passwordProblem = null, error = null)
                    }
                }

                CredentialsEvent.Submit -> {
                    submit()
                }
            }
        }

        private fun submit() {
            val current = _state.value
            if (current.loading) return
            val emailProblem = validateEmail(current.email)
            val passwordProblem = validatePassword(current.password, requireLength = false)
            if (emailProblem != null || passwordProblem != null) {
                _state.update { it.copy(emailProblem = emailProblem, passwordProblem = passwordProblem) }
                return
            }
            _state.update { it.copy(loading = true, error = null) }
            viewModelScope.launch {
                when (val result = auth.signIn(current.email, current.password)) {
                    // Success changes the session; the app's routing leaves this flow by itself.
                    is Outcome.Success -> {
                        _state.update { it.copy(loading = false) }
                    }

                    is Outcome.Failure -> {
                        if (result.error == FloveError.EmailNotConfirmed) {
                            // An unfinished sign-up: send a fresh code and let them enter it.
                            auth.resendSignUpCode(current.email)
                            _state.update { it.copy(loading = false) }
                            _effects.send(AuthEffect.ToVerify(current.email.trim(), recovery = false))
                        } else {
                            _state.update { it.copy(loading = false, error = result.error) }
                        }
                    }
                }
            }
        }
    }

@Composable
fun SignInScreen(
    state: CredentialsState,
    onEvent: (CredentialsEvent) -> Unit,
    onBack: () -> Unit,
    onForgotClick: () -> Unit,
    onSignUpClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AuthScaffold(
        title = stringResource(R.string.auth_sign_in_title),
        body = stringResource(R.string.auth_sign_in_body),
        onBack = onBack,
        modifier = modifier,
        bottom = {
            FloveButton(
                text = stringResource(R.string.auth_sign_in_action),
                onClick = { onEvent(CredentialsEvent.Submit) },
                modifier = Modifier.fillMaxWidth(),
                loading = state.loading,
            )
            FloveButton(
                text = stringResource(R.string.auth_no_account),
                onClick = onSignUpClick,
                modifier = Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Ghost,
            )
        },
    ) {
        CredentialFields(state, onEvent, newPassword = false)
        FloveButton(
            text = stringResource(R.string.auth_forgot_link),
            onClick = onForgotClick,
            variant = FloveButtonVariant.Ghost,
            size = FloveButtonSize.Small,
        )
    }
}

@Composable
fun SignInRoute(
    onBack: () -> Unit,
    onForgotClick: () -> Unit,
    onSignUpClick: () -> Unit,
    onEffect: (AuthEffect) -> Unit,
    viewModel: SignInViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.effects.collect(onEffect) }
    SignInScreen(state, viewModel::onEvent, onBack, onForgotClick, onSignUpClick)
}
