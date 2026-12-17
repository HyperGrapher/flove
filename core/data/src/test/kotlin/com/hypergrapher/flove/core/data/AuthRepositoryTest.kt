package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.EmailCodePurpose
import com.hypergrapher.flove.core.testing.FakeDeviceSettings
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AuthRepositoryTest {
    private fun TestScope.env() = DataTestEnv(backgroundScope, signedIn = false)

    private fun DataTestEnv.repo() = AuthRepository(auth, session, FakeDeviceSettings(), preferences, scope)

    @Test
    fun emailIsTrimmedAndLowerCasedBeforeItIsSent() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.repo().signUp("  Ada@Example.COM ", "secret-pass")
            env.repo().signIn("Ada@Example.com", "secret-pass")
            assertEquals(listOf("signUp:ada@example.com:en", "signIn:ada@example.com"), env.auth.calls)
            env.close()
        }

    @Test
    fun recoveryCodeSetsTheResetFlagBeforeTheSessionAppears() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val repo = env.repo()
            assertFalse(repo.passwordResetInProgress.value)
            assertTrue(repo.verifyCode("a@b.de", "123456", EmailCodePurpose.Recovery) is Outcome.Success)
            assertTrue(repo.passwordResetInProgress.value)
            assertEquals(SessionState.SignedIn("user-1"), env.session.state.value)

            assertTrue(repo.updatePassword("new-password") is Outcome.Success)
            assertFalse(repo.passwordResetInProgress.value)
            env.close()
        }

    @Test
    fun wrongRecoveryCodeClearsTheFlag() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val repo = env.repo()
            env.auth.nextError = IllegalStateException("FLOVE:CODE_INVALID")
            val result = repo.verifyCode("a@b.de", "000000", EmailCodePurpose.Recovery)
            assertTrue(result is Outcome.Failure)
            assertFalse(repo.passwordResetInProgress.value)
            env.close()
        }

    @Test
    fun signUpCodeDoesNotTouchTheResetFlag() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val repo = env.repo()
            repo.verifyCode("a@b.de", "123456", EmailCodePurpose.SignUp)
            assertFalse(repo.passwordResetInProgress.value)
            env.close()
        }

    @Test
    fun abandoningTheResetSignsOutAndClearsTheCache() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val repo = env.repo()
            repo.verifyCode("a@b.de", "123456", EmailCodePurpose.Recovery)
            repo.abandonPasswordReset()
            assertFalse(repo.passwordResetInProgress.value)
            assertEquals(1, env.auth.signOutCalls)
            assertTrue(env.cache.clearCalls >= 1)
            env.close()
        }

    @Test
    fun theResetFlagSurvivesARestart_M18() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.repo().verifyCode("a@b.de", "123456", EmailCodePurpose.Recovery)
            // a new process: a new repository reads the persisted flag
            val restarted = env.repo()
            assertTrue(restarted.passwordResetInProgress.value)
            restarted.updatePassword("new-secret-pass")
            assertFalse(env.repo().passwordResetInProgress.value)
            env.close()
        }

    @Test
    fun googleSignInPassesTokenAndRawNonce() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.repo().signInWithGoogle("tok", "raw")
            assertEquals(listOf("google:tok:raw"), env.auth.calls)
            env.close()
        }

    @Test
    fun errorsAreMappedToFloveErrors() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.auth.nextError =
                com.hypergrapher.flove.core.network
                    .EmailAlreadyRegisteredException()
            val result = env.repo().signUp("a@b.de", "secret-pass")
            assertEquals(FloveError.EmailInUse, (result as Outcome.Failure).error)
            env.close()
        }
}
