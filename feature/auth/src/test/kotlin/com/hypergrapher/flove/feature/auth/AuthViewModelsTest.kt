package com.hypergrapher.flove.feature.auth

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.OTP_LENGTH
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.EmailAlreadyRegisteredException
import com.hypergrapher.flove.core.network.EmailCodePurpose
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelsTest {
    @get:Rule
    val main = MainDispatcherRule()

    private fun TestScope.env() = AuthTestEnv(backgroundScope)

    // --- sign up ---

    @Test
    fun signUpRejectsBadInputWithoutCallingTheBackend() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = SignUpViewModel(env.repository)
            vm.onEvent(CredentialsEvent.EmailChanged("nope"))
            vm.onEvent(CredentialsEvent.PasswordChanged("short"))
            vm.onEvent(CredentialsEvent.Submit)
            assertEquals(EmailProblem.Invalid, vm.state.value.emailProblem)
            assertEquals(PasswordProblem.TooShort, vm.state.value.passwordProblem)
            assertTrue(env.source.calls.isEmpty())
        }

    @Test
    fun signUpSendsTheCodeAndAsksForVerification() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = SignUpViewModel(env.repository)
            val effects = mutableListOf<AuthEffect>()
            val job = backgroundCollect(vm.effects, effects)
            vm.onEvent(CredentialsEvent.EmailChanged(" Ada@Example.com "))
            vm.onEvent(CredentialsEvent.PasswordChanged("long-enough"))
            vm.onEvent(CredentialsEvent.Submit)
            assertEquals(listOf("signUp:ada@example.com:en"), env.source.calls)
            assertEquals(listOf<AuthEffect>(AuthEffect.ToVerify("Ada@Example.com", recovery = false)), effects)
            assertFalse(vm.state.value.loading)
            job.cancel()
        }

    @Test
    fun signUpWithATakenEmailShowsAnError() =
        runTest(main.dispatcher) {
            val env = env()
            env.source.nextError = EmailAlreadyRegisteredException()
            val vm = SignUpViewModel(env.repository)
            vm.onEvent(CredentialsEvent.EmailChanged("ada@example.com"))
            vm.onEvent(CredentialsEvent.PasswordChanged("long-enough"))
            vm.onEvent(CredentialsEvent.Submit)
            assertEquals(FloveError.EmailInUse, vm.state.value.error)
            // Editing a field clears the error.
            vm.onEvent(CredentialsEvent.EmailChanged("ada2@example.com"))
            assertNull(vm.state.value.error)
        }

    // --- sign in ---

    @Test
    fun signInDoesNotRequireEightCharacters() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = SignInViewModel(env.repository)
            vm.onEvent(CredentialsEvent.EmailChanged("ada@example.com"))
            vm.onEvent(CredentialsEvent.PasswordChanged("abc"))
            vm.onEvent(CredentialsEvent.Submit)
            assertEquals(listOf("signIn:ada@example.com"), env.source.calls)
            assertEquals(SessionState.SignedIn("user-1"), env.session.state.value)
        }

    @Test
    fun signInWithWrongPasswordShowsInvalidCredentials() =
        runTest(main.dispatcher) {
            val env = env()
            env.source.nextError = IllegalStateException("FLOVE:INVALID_CREDENTIALS")
            val vm = SignInViewModel(env.repository)
            vm.onEvent(CredentialsEvent.EmailChanged("ada@example.com"))
            vm.onEvent(CredentialsEvent.PasswordChanged("wrong-pass"))
            vm.onEvent(CredentialsEvent.Submit)
            assertEquals(FloveError.InvalidCredentials, vm.state.value.error)
        }

    @Test
    fun unconfirmedEmailResendsTheCodeAndOpensVerification() =
        runTest(main.dispatcher) {
            val env = env()
            env.source.nextError = IllegalStateException("FLOVE:EMAIL_NOT_CONFIRMED")
            val vm = SignInViewModel(env.repository)
            val effects = mutableListOf<AuthEffect>()
            val job = backgroundCollect(vm.effects, effects)
            vm.onEvent(CredentialsEvent.EmailChanged("ada@example.com"))
            vm.onEvent(CredentialsEvent.PasswordChanged("long-enough"))
            vm.onEvent(CredentialsEvent.Submit)
            assertEquals(listOf("signIn:ada@example.com", "resend:ada@example.com"), env.source.calls)
            assertEquals(listOf<AuthEffect>(AuthEffect.ToVerify("ada@example.com", recovery = false)), effects)
            job.cancel()
        }

    // --- forgot password ---

    @Test
    fun forgotPasswordSendsACodeAndOpensRecoveryVerification() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = ForgotPasswordViewModel(env.repository)
            val effects = mutableListOf<AuthEffect>()
            val job = backgroundCollect(vm.effects, effects)
            vm.onEvent(ForgotPasswordEvent.EmailChanged("ada@example.com"))
            vm.onEvent(ForgotPasswordEvent.Submit)
            assertEquals(listOf("reset:ada@example.com"), env.source.calls)
            assertEquals(listOf<AuthEffect>(AuthEffect.ToVerify("ada@example.com", recovery = true)), effects)
            job.cancel()
        }

    @Test
    fun forgotPasswordRejectsAnInvalidEmail() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = ForgotPasswordViewModel(env.repository)
            vm.onEvent(ForgotPasswordEvent.EmailChanged("x"))
            vm.onEvent(ForgotPasswordEvent.Submit)
            assertEquals(EmailProblem.Invalid, vm.state.value.emailProblem)
            assertTrue(env.source.calls.isEmpty())
        }

    // --- verify code ---

    @Test
    fun codeIsFilteredToDigitsAndSubmittedAtSixDigits() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = VerifyCodeViewModel("ada@example.com", false, env.repository)
            vm.onEvent(VerifyCodeEvent.CodeChanged("12 34a"))
            assertEquals("1234", vm.state.value.code)
            assertTrue(env.source.calls.isEmpty())
            vm.onEvent(VerifyCodeEvent.CodeChanged("123456789"))
            assertEquals(OTP_LENGTH, vm.state.value.code.length)
            assertEquals(listOf("verify:ada@example.com:123456:SignUp"), env.source.calls)
        }

    @Test
    fun wrongCodeIsClearedAndShowsAnError() =
        runTest(main.dispatcher) {
            val env = env()
            env.source.nextError = IllegalStateException("FLOVE:CODE_INVALID")
            val vm = VerifyCodeViewModel("ada@example.com", false, env.repository)
            vm.onEvent(VerifyCodeEvent.CodeChanged("000000"))
            assertEquals(FloveError.CodeInvalid, vm.state.value.error)
            assertEquals("", vm.state.value.code)
        }

    @Test
    fun recoveryCodeUsesTheRecoveryPurposeAndStartsTheReset() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = VerifyCodeViewModel("ada@example.com", true, env.repository)
            vm.onEvent(VerifyCodeEvent.CodeChanged("123456"))
            assertEquals(listOf("verify:ada@example.com:123456:Recovery"), env.source.calls)
            assertTrue(env.repository.passwordResetInProgress.value)
        }

    @Test
    fun resendIsLockedFor45SecondsThenWorks() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = VerifyCodeViewModel("ada@example.com", false, env.repository)
            assertEquals(RESEND_COOLDOWN_SECONDS, vm.state.value.resendIn)
            vm.onEvent(VerifyCodeEvent.Resend)
            assertTrue(env.source.calls.isEmpty())

            advanceTimeBy(30_001)
            assertEquals(RESEND_COOLDOWN_SECONDS - 30, vm.state.value.resendIn)
            advanceTimeBy(15_000)
            assertEquals(0, vm.state.value.resendIn)

            vm.onEvent(VerifyCodeEvent.Resend)
            assertEquals(listOf("resend:ada@example.com"), env.source.calls)
            assertTrue(vm.state.value.resentNotice)
            assertEquals(RESEND_COOLDOWN_SECONDS, vm.state.value.resendIn)
        }

    // --- new password ---

    @Test
    fun newPasswordMustBeLongEnoughThenIsSaved() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = NewPasswordViewModel(env.repository)
            vm.onEvent(NewPasswordEvent.PasswordChanged("short"))
            vm.onEvent(NewPasswordEvent.Submit)
            assertEquals(PasswordProblem.TooShort, vm.state.value.problem)
            assertTrue(env.source.calls.isEmpty())

            vm.onEvent(NewPasswordEvent.PasswordChanged("long-enough"))
            vm.onEvent(NewPasswordEvent.Submit)
            assertEquals(listOf("updatePassword"), env.source.calls)
        }

    @Test
    fun leavingNewPasswordSignsOutAndEndsTheReset() =
        runTest(main.dispatcher) {
            val env = env()
            env.repository.verifyCode("ada@example.com", "123456", EmailCodePurpose.Recovery)
            val vm = NewPasswordViewModel(env.repository)
            vm.abandon()
            assertFalse(env.repository.passwordResetInProgress.value)
            assertEquals(1, env.source.signOutCalls)
        }

    private fun <T> TestScope.backgroundCollect(
        flow: kotlinx.coroutines.flow.Flow<T>,
        into: MutableList<T>,
    ) = launch(UnconfinedTestDispatcher(testScheduler)) { flow.collect { into += it } }
}
