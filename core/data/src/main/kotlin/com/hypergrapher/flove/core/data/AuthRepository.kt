package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.datastore.UserPreferences
import com.hypergrapher.flove.core.network.AuthDataSource
import com.hypergrapher.flove.core.network.EmailCodePurpose
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Account actions for the sign-in screens. The session itself is observed through [SessionRepository]. */
@Singleton
class AuthRepository
    @Inject
    constructor(
        private val auth: AuthDataSource,
        private val session: SessionRepository,
        private val device: DeviceSettings,
        private val preferences: UserPreferences,
        @ApplicationScope scope: CoroutineScope,
    ) {
        private val resetInProgress = MutableStateFlow(false)

        init {
            // M18: after the app was killed on the new-password screen the recovery session is not a normal sign-in.
            scope.launch { if (preferences.passwordResetPending.first()) resetInProgress.value = true }
        }

        private suspend fun setResetInProgress(value: Boolean) {
            resetInProgress.value = value
            preferences.setPasswordResetPending(value)
        }

        /**
         * True from the moment a password-reset code is accepted until the new password is saved. The code signs
         * the user in, but the app must keep showing the "new password" screen instead of moving on.
         */
        val passwordResetInProgress: StateFlow<Boolean> = resetInProgress

        suspend fun signUp(
            email: String,
            password: String,
        ): Outcome<Unit> = runCatchingFlove { auth.signUpWithEmail(email.normalized(), password, device.language) }

        suspend fun signIn(
            email: String,
            password: String,
        ): Outcome<Unit> = runCatchingFlove { auth.signInWithEmail(email.normalized(), password) }

        suspend fun verifyCode(
            email: String,
            code: String,
            purpose: EmailCodePurpose,
        ): Outcome<Unit> {
            // Set first: verifying signs the user in, and routing must not skip the new-password screen.
            if (purpose == EmailCodePurpose.Recovery) setResetInProgress(true)
            val result = runCatchingFlove { auth.verifyEmailCode(email.normalized(), code, purpose) }
            if (result is Outcome.Failure) setResetInProgress(false)
            return result
        }

        suspend fun resendSignUpCode(email: String): Outcome<Unit> =
            runCatchingFlove {
                auth.resendSignUpCode(email.normalized())
            }

        suspend fun sendPasswordResetCode(email: String): Outcome<Unit> =
            runCatchingFlove { auth.sendPasswordResetCode(email.normalized()) }

        suspend fun updatePassword(newPassword: String): Outcome<Unit> {
            val result = runCatchingFlove { auth.updatePassword(newPassword) }
            if (result is Outcome.Success) setResetInProgress(false)
            return result
        }

        /** The user left the new-password screen: end the recovery session so nobody stays signed in by accident. */
        suspend fun abandonPasswordReset() {
            setResetInProgress(false)
            session.signOut()
        }

        suspend fun signInWithGoogle(
            idToken: String,
            rawNonce: String,
        ): Outcome<Unit> = runCatchingFlove { auth.signInWithGoogle(idToken, rawNonce) }

        private fun String.normalized() = trim().lowercase()
    }
