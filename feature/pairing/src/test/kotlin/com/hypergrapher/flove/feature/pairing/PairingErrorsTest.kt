package com.hypergrapher.flove.feature.pairing

import com.hypergrapher.flove.core.common.FloveError
import org.junit.Assert.assertEquals
import org.junit.Test

/** Every reason an invite can fail says something of its own; the screenshots show only two of them. */
class PairingErrorsTest {
    @Test
    fun everyInviteErrorHasItsOwnText() {
        val errors =
            listOf(
                FloveError.InviteInvalid,
                FloveError.InviteExpired,
                FloveError.InviteUsed,
                FloveError.OwnInvite,
                FloveError.AlreadyPaired,
                FloveError.TooManyRequests,
                FloveError.Network,
            )
        val texts = errors.map { it.pairingMessage() }.toSet()
        assertEquals(errors.size, texts.size)
    }
}
