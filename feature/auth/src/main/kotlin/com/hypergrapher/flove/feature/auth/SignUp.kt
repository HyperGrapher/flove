package com.hypergrapher.flove.feature.auth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.AuthRepository
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CredentialsState(
    val email: String = "",
    val password: String = "",
    val emailProblem: EmailProblem? = null,
    val passwordProblem: PasswordProblem? = null,
    val loading: Boolean = false,
    val error: FloveError? = null,
)

sealed interface CredentialsEvent {
    data class EmailChanged(
        val value: String,
    ) : CredentialsEvent

    data class PasswordChanged(
        val value: String,
    ) : CredentialsEvent

    data object Submit : CredentialsEvent
}

@HiltViewModel
class SignUpViewModel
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
            val passwordProblem = validatePassword(current.password)
            if (emailProblem != null || passwordProblem != null) {
                _state.update { it.copy(emailProblem = emailProblem, passwordProblem = passwordProblem) }
                return
            }
            _state.update { it.copy(loading = true, error = null) }
            viewModelScope.launch {
                when (val result = auth.signUp(current.email, current.password)) {
                    is Outcome.Success -> {
                        _state.update { it.copy(loading = false) }
                        _effects.send(AuthEffect.ToVerify(current.email.trim(), recovery = false))
                    }

                    is Outcome.Failure -> {
                        _state.update { it.copy(loading = false, error = result.error) }
                    }
                }
            }
        }
    }

/** Fields shared by sign-up and sign-in. */
@Composable
internal fun CredentialFields(
    state: CredentialsState,
    onEvent: (CredentialsEvent) -> Unit,
    newPassword: Boolean,
) {
    val focus = LocalFocusManager.current
    FloveTextField(
        value = state.email,
        onValueChange = { onEvent(CredentialsEvent.EmailChanged(it)) },
        label = stringResource(R.string.auth_label_email),
        error = state.emailProblem?.let { stringResource(it.message()) },
        enabled = !state.loading,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
        contentType = ContentType.EmailAddress,
    )
    FloveTextField(
        value = state.password,
        onValueChange = { onEvent(CredentialsEvent.PasswordChanged(it)) },
        label = stringResource(R.string.auth_label_password),
        error = state.passwordProblem?.let { stringResource(it.message()) },
        password = true,
        enabled = !state.loading,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onEvent(CredentialsEvent.Submit) }),
        contentType = if (newPassword) ContentType.NewPassword else ContentType.Password,
    )
    state.error?.let {
        Text(text = stringResource(it.authMessage()), style = FloveTheme.type.small, color = FloveTheme.colors.error)
    }
}

@Composable
fun SignUpScreen(
    state: CredentialsState,
    onEvent: (CredentialsEvent) -> Unit,
    onBack: () -> Unit,
    onSignInClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AuthScaffold(
        title = stringResource(R.string.auth_sign_up_title),
        body = stringResource(R.string.auth_sign_up_body),
        onBack = onBack,
        modifier = modifier,
        bottom = {
            FloveButton(
                text = stringResource(R.string.auth_sign_up_action),
                onClick = { onEvent(CredentialsEvent.Submit) },
                modifier = Modifier.fillMaxWidth(),
                loading = state.loading,
            )
            FloveButton(
                text = stringResource(R.string.auth_have_account),
                onClick = onSignInClick,
                modifier = Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Ghost,
            )
        },
    ) {
        CredentialFields(state, onEvent, newPassword = true)
        Text(
            text = stringResource(R.string.auth_hint_password),
            style = FloveTheme.type.small,
            color = FloveTheme.colors.text3,
        )
    }
}

@Composable
fun SignUpRoute(
    onBack: () -> Unit,
    onSignInClick: () -> Unit,
    onEffect: (AuthEffect) -> Unit,
    viewModel: SignUpViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.effects.collect(onEffect) }
    SignUpScreen(state, viewModel::onEvent, onBack, onSignInClick)
}
