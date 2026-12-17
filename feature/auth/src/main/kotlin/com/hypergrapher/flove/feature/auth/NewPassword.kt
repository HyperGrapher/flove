package com.hypergrapher.flove.feature.auth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NewPasswordState(
    val password: String = "",
    val problem: PasswordProblem? = null,
    val loading: Boolean = false,
    val error: FloveError? = null,
)

sealed interface NewPasswordEvent {
    data class PasswordChanged(
        val value: String,
    ) : NewPasswordEvent

    data object Submit : NewPasswordEvent
}

@HiltViewModel
class NewPasswordViewModel
    @Inject
    constructor(
        private val auth: AuthRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(NewPasswordState())
        val state: StateFlow<NewPasswordState> = _state

        fun onEvent(event: NewPasswordEvent) {
            when (event) {
                is NewPasswordEvent.PasswordChanged -> {
                    _state.update {
                        it.copy(
                            password = event.value,
                            problem = null,
                            error = null,
                        )
                    }
                }

                NewPasswordEvent.Submit -> {
                    submit()
                }
            }
        }

        /** Leaving without saving ends the recovery session, so nobody stays signed in by accident. */
        fun abandon() {
            viewModelScope.launch { auth.abandonPasswordReset() }
        }

        private fun submit() {
            val current = _state.value
            if (current.loading) return
            validatePassword(current.password)?.let { problem ->
                _state.update { it.copy(problem = problem) }
                return
            }
            _state.update { it.copy(loading = true, error = null) }
            viewModelScope.launch {
                when (val result = auth.updatePassword(current.password)) {
                    // Saved: the reset flag clears and routing moves on.
                    is Outcome.Success -> _state.update { it.copy(loading = false) }

                    is Outcome.Failure -> _state.update { it.copy(loading = false, error = result.error) }
                }
            }
        }
    }

@Composable
fun NewPasswordScreen(
    state: NewPasswordState,
    onEvent: (NewPasswordEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AuthScaffold(
        title = stringResource(R.string.auth_new_password_title),
        body = stringResource(R.string.auth_new_password_body),
        onBack = onBack,
        modifier = modifier,
        bottom = {
            FloveButton(
                text = stringResource(R.string.auth_new_password_action),
                onClick = { onEvent(NewPasswordEvent.Submit) },
                modifier = Modifier.fillMaxWidth(),
                loading = state.loading,
            )
        },
    ) {
        FloveTextField(
            value = state.password,
            onValueChange = { onEvent(NewPasswordEvent.PasswordChanged(it)) },
            label = stringResource(R.string.auth_label_new_password),
            error = state.problem?.let { stringResource(it.message()) },
            password = true,
            enabled = !state.loading,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onEvent(NewPasswordEvent.Submit) }),
            contentType = ContentType.NewPassword,
        )
        Text(
            text = stringResource(R.string.auth_hint_password),
            style = FloveTheme.type.small,
            color = FloveTheme.colors.text3,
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
fun NewPasswordRoute(
    onAbandoned: () -> Unit,
    viewModel: NewPasswordViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val leave = {
        viewModel.abandon()
        onAbandoned()
    }
    // M18: Back must not leave the user signed in by the recovery code without a new password.
    androidx.activity.compose.BackHandler(onBack = leave)
    NewPasswordScreen(state, viewModel::onEvent, onBack = leave)
}
