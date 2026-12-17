package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.InvitePreview
import com.hypergrapher.flove.core.network.FloveServerException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PairingRepositoryTest {
    private fun TestScope.env() = DataTestEnv(backgroundScope)

    @Test
    fun myInviteReusesTheOpenCodeAndCreatesOneOtherwise() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val first = env.pairing.myInvite() as Outcome.Success
            assertEquals("ABC234", first.value.code)
            assertEquals(listOf("current", "create"), env.pairingSource.calls)

            env.pairingSource.calls.clear()
            val second = env.pairing.myInvite() as Outcome.Success
            assertEquals("ABC234", second.value.code)
            assertEquals(listOf("current"), env.pairingSource.calls)
            env.close()
        }

    @Test
    fun serverErrorsOfAPreviewBecomeFloveErrors() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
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
                assertEquals(code, Outcome.Failure(expected), env.pairing.preview("ABC234"))
            }
            env.close()
        }

    @Test
    fun previewShowsWhoseCodeItIs() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.pairingSource.previews["ABC234"] = InvitePreview("Deniz", null)
            assertEquals(Outcome.Success(InvitePreview("Deniz", null)), env.pairing.preview("ABC234"))
            env.close()
        }

    @Test
    fun acceptRefreshesTheCoupleAndMarksTheCelebration() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.pairingSource.previews["ABC234"] = InvitePreview("Deniz", null)
            env.pairingSource.onAccepted = { env.coupleSource.snapshot = COUPLE }
            env.pairing.rememberInviteCode("abc 234")
            assertEquals("ABC234", env.pairing.pendingInviteCode.first())

            assertEquals(Outcome.Success(Unit), env.pairing.accept("ABC234"))

            assertEquals(COUPLE, env.couples.observe().first())
            assertTrue(env.celebration.isPending.value)
            assertNull("the link code is used up", env.pairing.pendingInviteCode.first())
            env.close()
        }

    @Test
    fun aFailedAcceptChangesNothing() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.pairing.rememberInviteCode("ABC234")
            val result = env.pairing.accept("ABC234")
            assertEquals(Outcome.Failure(FloveError.InviteInvalid), result)
            assertFalse(env.celebration.isPending.value)
            assertEquals("ABC234", env.pairing.pendingInviteCode.first())
            env.close()
        }

    @Test
    fun awaitPartnerFindsTheCoupleThroughARealtimeHint() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val waiting = async { env.pairing.awaitPartner().first() }
            yield()
            assertFalse(waiting.isCompleted)

            env.coupleSource.snapshot = COUPLE
            env.realtimeSource.emitPartnerJoined()
            waiting.await()

            assertTrue(env.celebration.isPending.value)
            assertEquals(COUPLE, env.couples.observe().first())
            env.close()
        }

    @Test
    fun awaitPartnerPollsEveryTenSecondsWhenRealtimeIsSilent() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val waiting = async { env.pairing.awaitPartner().first() }
            yield()

            advanceTimeBy(PAIRING_POLL_MS + 1)
            assertFalse("nobody joined yet", waiting.isCompleted)
            assertEquals(1, env.coupleSource.fetchCalls)

            env.coupleSource.snapshot = COUPLE
            advanceTimeBy(PAIRING_POLL_MS)
            waiting.await()
            assertTrue(env.celebration.isPending.value)
            env.close()
        }
}
