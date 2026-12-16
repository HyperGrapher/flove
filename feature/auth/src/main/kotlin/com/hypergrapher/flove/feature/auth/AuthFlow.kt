package com.hypergrapher.flove.feature.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.hypergrapher.flove.core.data.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class AuthFlowViewModel
    @Inject
    constructor(
        auth: AuthRepository,
    ) : ViewModel() {
        /** True between a verified recovery code and the new password: the app stays on the auth flow. */
        val passwordResetInProgress: StateFlow<Boolean> = auth.passwordResetInProgress
    }

/** The signed-out part of the app: Welcome, sign up, sign in, code entry and password reset. */
@Composable
fun AuthFlow(viewModel: AuthFlowViewModel = hiltViewModel()) {
    val backStack = rememberNavBackStack(WelcomeKey)
    val resetInProgress by viewModel.passwordResetInProgress.collectAsStateWithLifecycle()

    LaunchedEffect(resetInProgress) {
        if (resetInProgress && backStack.lastOrNull() != NewPasswordKey) {
            backStack.add(NewPasswordKey)
        }
    }

    val onEffect: (AuthEffect) -> Unit = { effect ->
        when (effect) {
            is AuthEffect.ToVerify -> backStack.add(VerifyCodeKey(effect.email, effect.recovery))
        }
    }
    val back: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
    val toWelcome: () -> Unit = {
        backStack.clear()
        backStack.add(WelcomeKey)
    }

    NavDisplay(
        backStack = backStack,
        onBack = back,
        entryDecorators =
            listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
        entryProvider =
            entryProvider<NavKey> {
                entry<WelcomeKey> { WelcomeRoute(onEmailClick = { backStack.add(SignUpKey) }) }
                entry<SignUpKey> {
                    SignUpRoute(
                        onBack = back,
                        onSignInClick = { backStack.add(SignInKey) },
                        onEffect = onEffect,
                    )
                }
                entry<SignInKey> {
                    SignInRoute(
                        onBack = back,
                        onForgotClick = { backStack.add(ForgotPasswordKey) },
                        onSignUpClick = back,
                        onEffect = onEffect,
                    )
                }
                entry<ForgotPasswordKey> { ForgotPasswordRoute(onBack = back, onEffect = onEffect) }
                entry<VerifyCodeKey> { key -> VerifyCodeRoute(key.email, key.recovery, onBack = back) }
                entry<NewPasswordKey> { NewPasswordRoute(onAbandoned = toWelcome) }
            },
    )
}
