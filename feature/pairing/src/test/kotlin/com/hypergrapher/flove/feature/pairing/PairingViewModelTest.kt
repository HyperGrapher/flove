package com.hypergrapher.flove.feature.pairing

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.model.InvitePreview
import com.hypergrapher.flove.core.network.FloveServerException
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PairingViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context =
        androidx.test.core.app.ApplicationProvider
            .getApplicationContext<android.content.Context>()

    private fun TestScope.setUp(): Pair<PairingViewModel, FeatureEnv> {
        val env = FeatureEnv(context, backgroundScope)
        env.pairingSource.previews["F4K9Q2"] = InvitePreview("Deniz", null)
        val vm = PairingViewModel(env.pairing, env.session, env.signedUrls, env.clock)
        return vm to env
    }

    @Test
    fun showsMyCodeWithItsRemainingHours() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            val invite = vm.state.value.invite as InviteUi.Ready
            assertEquals("ABC234", invite.code)
            // the fake invite ends 2026-12-17 10:00 UTC; the fixed clock is 2026-12-16 17:00 UTC
            assertEquals(17, invite.hoursLeft)
            env.close()
        }

    @Test
    fun aFailedCodeLoadShowsTheErrorAndRetryWorks() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.pairingSource.error = java.io.IOException("offline")
            val vm = PairingViewModel(env.pairing, env.session, env.signedUrls, env.clock)
            assertEquals(InviteUi.Failed(FloveError.Network), vm.state.value.invite)

            env.pairingSource.error = null
            vm.loadInvite()
            assertTrue(vm.state.value.invite is InviteUi.Ready)
            env.close()
        }

    @Test
    fun typingNormalizesTheCodeAndLooksItUpWhenComplete() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            vm.onCodeChange("f4k")
            assertEquals("F4K", vm.state.value.entered)
            assertNull(vm.state.value.preview)
            vm.onCodeChange("f4 k9-q2 extra")
            assertEquals("F4K9Q2", vm.state.value.entered)
            assertEquals(
                "Deniz",
                vm.state.value.preview
                    ?.displayName,
            )
            assertFalse(vm.state.value.lookingUp)
            env.close()
        }

    @Test
    fun everyKindOfBadCodeShowsItsError() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            val cases =
                mapOf(
                    "INVITE_INVALID" to FloveError.InviteInvalid,
                    "INVITE_EXPIRED" to FloveError.InviteExpired,
                    "INVITE_USED" to FloveError.InviteUsed,
                    "OWN_INVITE" to FloveError.OwnInvite,
                    "ALREADY_PAIRED" to FloveError.AlreadyPaired,
                    "TOO_MANY_ATTEMPTS" to FloveError.TooManyRequests,
                )
            cases.forEach { (code, expected) ->
                env.pairingSource.error = FloveServerException(code)
                vm.onCodeChange("")
                vm.onCodeChange("F4K9Q2")
                assertEquals(code, expected, vm.state.value.entryError)
                assertNull(vm.state.value.preview)
            }
            env.close()
        }

    @Test
    fun editingTheCodeClearsTheError() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            env.pairingSource.error = FloveServerException("INVITE_EXPIRED")
            vm.onCodeChange("F4K9Q2")
            assertNotNull(vm.state.value.entryError)
            vm.onCodeChange("F4K9Q")
            assertNull(vm.state.value.entryError)
            env.close()
        }

    @Test
    fun acceptingPairsUsAndTheCoupleAppears() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            env.pairingSource.onAccepted = { env.coupleSource.snapshot = TEST_COUPLE }
            vm.onCodeChange("F4K9Q2")
            vm.accept()
            vm.state.first { !it.accepting }
            assertTrue(env.pairingSource.calls.contains("accept:F4K9Q2"))
            assertEquals(TEST_COUPLE, env.couples.observe().first())
            assertTrue(env.celebration.isPending.value)
            assertFalse(vm.state.value.accepting)
            env.close()
        }

    @Test
    fun aRejectedAcceptClosesTheSheetAndShowsWhy() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            vm.onCodeChange("F4K9Q2")
            env.pairingSource.previews.remove("F4K9Q2")
            env.pairingSource.error = FloveServerException("INVITE_USED")
            vm.accept()
            assertNull(vm.state.value.preview)
            assertEquals(FloveError.InviteUsed, vm.state.value.entryError)
            assertFalse(vm.state.value.accepting)
            env.close()
        }

    @Test
    fun dismissingThePreviewForgetsALinkCode() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            env.pairing.rememberInviteCode("F4K9Q2")
            assertEquals("a link code fills the boxes", "F4K9Q2", vm.state.value.entered)
            assertNotNull(vm.state.value.preview)

            vm.dismissPreview()
            assertNull(vm.state.value.preview)
            assertNull(env.pairing.pendingInviteCode.first())
            env.close()
        }

    @Test
    fun acceptWithoutAPreviewDoesNothing() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            vm.accept()
            assertFalse(env.pairingSource.calls.any { it.startsWith("accept") })
            env.close()
        }
}
