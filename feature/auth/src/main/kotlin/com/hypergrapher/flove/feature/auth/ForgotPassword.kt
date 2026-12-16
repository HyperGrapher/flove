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

data class ForgotPasswordState(
    val email: String = "",
    val emailProblem: EmailProblem? = null,
    val loading: Boolean = false,
    val error: FloveError? = null,
)

sealed interface ForgotPasswordEvent {
    data class EmailChanged(
        val value: String,
    ) : ForgotPasswordEvent

    data object Submit : ForgotPasswordEvent
}

@HiltViewModel
class ForgotPasswordViewModel
    @Inject
    constructor(
        private val auth: AuthRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(ForgotPasswordState())
        val state: StateFlow<ForgotPasswordState> = _state
        private val _effects = Channel<AuthEffect>(Channel.BUFFERED)
        val effects: Flow<AuthEffect> = _effects.receiveAsFlow()

        fun onEvent(event: ForgotPasswordEvent) {
            when (event) {
                is ForgotPasswordEvent.EmailChanged -> {
                    _state.update {
                        it.copy(
                            email = event.value,
                            emailProblem = null,
                            error = null,
                        )
                    }
                }

                ForgotPasswordEvent.Submit -> {
                    submit()
                }
            }
        }

        private fun submit() {
            val current = _state.value
            if (current.loading) return
            validateEmail(current.email)?.let { problem ->
                _state.update { it.copy(emailProblem = problem) }
                return
            }
            _state.update { it.copy(loading = true, error = null) }
            viewModelScope.launch {
                when (val result = auth.sendPasswordResetCode(current.email)) {
                    is Outcome.Success -> {
                        _state.update { it.copy(loading = false) }
                        _effects.send(AuthEffect.ToVerify(current.email.trim(), recovery = true))
                    }

                    is Outcome.Failure -> {
                        _state.update { it.copy(loading = false, error = result.error) }
                    }
                }
            }
        }
    }

@Composable
fun ForgotPasswordScreen(
    state: ForgotPasswordState,
    onEvent: (ForgotPasswordEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AuthScaffold(
        title = stringResource(R.string.auth_forgot_title),
        body = stringResource(R.string.auth_forgot_body),
        onBack = onBack,
        modifier = modifier,
        bottom = {
            FloveButton(
                text = stringResource(R.string.auth_forgot_action),
                onClick = { onEvent(ForgotPasswordEvent.Submit) },
                modifier = Modifier.fillMaxWidth(),
                loading = state.loading,
            )
        },
    ) {
        FloveTextField(
            value = state.email,
            onValueChange = { onEvent(ForgotPasswordEvent.EmailChanged(it)) },
            label = stringResource(R.string.auth_label_email),
            error = state.emailProblem?.let { stringResource(it.message()) },
            enabled = !state.loading,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onEvent(ForgotPasswordEvent.Submit) }),
            contentType = ContentType.EmailAddress,
        )
        state.error?.let {
            Text(
                text = stringResource(it.authMessage()),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.error,
            )
        }
    }
}

@Composable
fun ForgotPasswordRoute(
    onBack: () -> Unit,
    onEffect: (AuthEffect) -> Unit,
    viewModel: ForgotPasswordViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.effects.collect(onEffect) }
    ForgotPasswordScreen(state, viewModel::onEvent, onBack)
}
