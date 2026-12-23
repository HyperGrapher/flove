package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

class FloveErrorsTest {
    @Test
    fun everyServerCodeMapsToItsError() {
        val cases =
            mapOf(
                "FLOVE:NOT_PAIRED" to FloveError.NotPaired,
                "FLOVE:NOT_MEMBER" to FloveError.NotPaired,
                "FLOVE:PREMIUM_REQUIRED" to FloveError.PremiumRequired,
                "FLOVE:LIMIT_REACHED:appreciations" to FloveError.LimitReached("appreciations"),
                "FLOVE:INVALID:body" to FloveError.Validation("body"),
                "FLOVE:CONFLICT" to FloveError.Conflict,
                "FLOVE:NOT_FOUND" to FloveError.NotFound,
                "FLOVE:FORBIDDEN" to FloveError.Forbidden,
                // review M17 L3: the Edge Functions on an invalid token
                "FLOVE:UNAUTHORIZED" to FloveError.Unauthorized,
                "FLOVE:EMAIL_IN_USE" to FloveError.EmailInUse,
                "FLOVE:INVALID_CREDENTIALS" to FloveError.InvalidCredentials,
                "FLOVE:EMAIL_NOT_CONFIRMED" to FloveError.EmailNotConfirmed,
                "FLOVE:WEAK_PASSWORD" to FloveError.WeakPassword,
                "FLOVE:CODE_INVALID" to FloveError.CodeInvalid,
                "FLOVE:TOO_MANY_REQUESTS" to FloveError.TooManyRequests,
                "FLOVE:TOO_MANY_ATTEMPTS" to FloveError.TooManyRequests,
                "FLOVE:INVITE_INVALID" to FloveError.InviteInvalid,
                "FLOVE:INVITE_EXPIRED" to FloveError.InviteExpired,
                "FLOVE:INVITE_USED" to FloveError.InviteUsed,
                "FLOVE:OWN_INVITE" to FloveError.OwnInvite,
                "FLOVE:ALREADY_PAIRED" to FloveError.AlreadyPaired,
                "FLOVE:SOMETHING_NEW" to FloveError.Unknown,
            )
        cases.forEach { (message, expected) -> assertEquals(message, expected, floveErrorFromMessage(message)) }
    }

    @Test
    fun codeIsFoundInsideALongerMessage() {
        assertEquals(
            FloveError.LimitReached("letters"),
            floveErrorFromMessage("""{"message":"FLOVE:LIMIT_REACHED:letters","code":"P0001"}"""),
        )
    }

    @Test
    fun plainMessagesAreNotFloveErrors() {
        assertNull(floveErrorFromMessage("duplicate key value violates unique constraint"))
        assertNull(floveErrorFromMessage(null))
    }

    @Test
    fun networkProblemsMapToNetwork() {
        assertEquals(FloveError.Network, IOException("reset").toFloveError())
        assertEquals(FloveError.Network, UnknownHostException("x").toFloveError())
        assertEquals(FloveError.Network, IllegalStateException("wrapped", IOException("reset")).toFloveError())
    }

    @Test
    fun anythingElseIsUnknown() {
        assertEquals(FloveError.Unknown, IllegalArgumentException("boom").toFloveError())
    }

    @Test
    fun floveCodeBeatsTheExceptionType() {
        assertEquals(FloveError.PremiumRequired, IOException("FLOVE:PREMIUM_REQUIRED").toFloveError())
    }

    @Test
    fun runCatchingFloveWrapsResults() =
        runTest {
            assertEquals(Outcome.Success(3), runCatchingFlove { 1 + 2 })
            assertEquals(Outcome.Failure(FloveError.Network), runCatchingFlove { throw IOException("offline") })
        }

    @Test
    fun cancellationIsNeverSwallowed() =
        runTest {
            assertThrows(CancellationException::class.java) {
                kotlinx.coroutines.runBlocking { runCatchingFlove { throw CancellationException("stop") } }
            }
        }

    @Test
    fun aNotPairedAnswerTellsTheAppSoItCanLeaveTheCouple_M4() =
        runTest {
            var told = 0
            FloveErrorEvents.onNotPaired = { told++ }
            try {
                runCatchingFlove { throw FloveServerException("NOT_PAIRED") }
                runCatchingFlove { throw FloveServerException("NOT_FOUND") }
                assertEquals("only NOT_PAIRED counts", 1, told)
            } finally {
                FloveErrorEvents.onNotPaired = null
            }
        }
}
