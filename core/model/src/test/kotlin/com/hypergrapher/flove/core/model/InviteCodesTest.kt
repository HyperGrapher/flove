package com.hypergrapher.flove.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InviteCodesTest {
    @Test
    fun normalizeUppercasesAndDropsSpacesAndDashes() {
        assertEquals("ABC234", InviteCodes.normalize(" abc-234 "))
    }

    @Test
    fun normalizeDropsCharactersThatCanNeverBeInACode() {
        // 0 O 1 I L are not in the alphabet, so a typed "O" or "1" simply does not count.
        assertEquals("ABC", InviteCodes.normalize("A0B1C"))
        assertEquals("AB", InviteCodes.normalize("AOIlB"))
        assertEquals("", InviteCodes.normalize("0O1IL"))
    }

    @Test
    fun normalizeCutsAtSixCharacters() {
        assertEquals("ABCDEF", InviteCodes.normalize("abcdefghjk"))
        assertEquals(INVITE_CODE_LENGTH, InviteCodes.normalize("ABCDEFGHJK").length)
    }

    @Test
    fun onlyAFullCodeIsComplete() {
        assertTrue(InviteCodes.isComplete("F4K9Q2"))
        assertFalse(InviteCodes.isComplete("F4K9Q"))
        assertFalse(InviteCodes.isComplete("F4K9Q0"))
        assertFalse(InviteCodes.isComplete("f4k9q2"))
    }

    @Test
    fun theLinkRoundTrips() {
        assertEquals("flove://invite/ABC234", InviteCodes.link("ABC234"))
        assertEquals("ABC234", InviteCodes.fromLink("flove", "invite", "/ABC234"))
    }

    @Test
    fun linkParsingIsStrict() {
        assertEquals("ABC234", InviteCodes.fromLink("flove", "invite", "/abc234"))
        assertNull(InviteCodes.fromLink("https", "invite", "/ABC234"))
        assertNull(InviteCodes.fromLink("flove", "auth", "/ABC234"))
        assertNull(InviteCodes.fromLink("flove", "invite", "/ABC"))
        assertNull(InviteCodes.fromLink("flove", "invite", null))
        assertNull(InviteCodes.fromLink(null, null, null))
    }
}
