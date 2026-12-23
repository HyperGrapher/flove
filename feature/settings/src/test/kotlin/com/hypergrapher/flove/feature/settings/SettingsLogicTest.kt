package com.hypergrapher.flove.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class SettingsLogicTest {
    @Test
    fun theNameConfirmsWhateverItsCaseAndSpaces() {
        assertTrue(SettingsLogic.confirms(" deniz ", "Deniz"))
        assertTrue(SettingsLogic.confirms("Anna  Lena", "Anna Lena"))
        // e with an accent, once as one character and once as two
        assertTrue(SettingsLogic.confirms("Rene\u0301e", "Ren\u00e9e"))
    }

    @Test
    fun anythingElseDoesNot() {
        assertFalse(SettingsLogic.confirms("", "Deniz"))
        assertFalse(SettingsLogic.confirms("Den", "Deniz"))
        assertFalse(SettingsLogic.confirms("Denize", "Deniz"))
    }

    // changed by review M17 L8: an empty field no longer confirms, the word does
    @Test
    fun aPartnerWithoutANameIsNotAPlaceToGetStuck() = assertTrue(SettingsLogic.confirms("unpair", " "))

    @Test
    fun zonesAreCalledByTheirCity() {
        assertEquals("Istanbul", SettingsLogic.city(ZoneId.of("Europe/Istanbul")))
        assertEquals("New York", SettingsLogic.city(ZoneId.of("America/New_York")))
        assertEquals("UTC", SettingsLogic.city(ZoneId.of("UTC")))
    }

    @Test
    fun theFileIsNamedByTheDayWhereIAm() =
        assertEquals(
            "flove-export-2026-12-24.json",
            SettingsLogic.exportName(Instant.parse("2026-12-23T23:30:00Z"), ZoneId.of("Europe/Berlin")),
        )
}
