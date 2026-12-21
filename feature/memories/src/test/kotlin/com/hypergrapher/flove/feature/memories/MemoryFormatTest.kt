package com.hypergrapher.flove.feature.memories

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.Month
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class MemoryFormatTest {
    @Test
    fun aShortDateIsMonthAndDay() {
        assertEquals("Dec 6", MemoryFormat.monthDay(LocalDate.of(2026, 12, 6), Locale.US))
        assertEquals("6. Dez.", MemoryFormat.monthDay(LocalDate.of(2026, 12, 6), Locale.GERMANY))
    }

    /** Review M11 M7: German puts the day first. */
    @Test
    fun aGermanShortDateReadsDayThenMonth() {
        assertEquals("19. Dez.", MemoryFormat.monthDay(LocalDate.of(2026, 12, 19), Locale.GERMAN))
        assertEquals("Dec 19", MemoryFormat.monthDay(LocalDate.of(2026, 12, 19), Locale.ENGLISH))
    }

    @Test
    fun aMonthHeadingNamesTheMonthAndYear() {
        assertEquals("December 2026", MemoryFormat.monthHeading(2026, Month.DECEMBER, Locale.US))
        assertEquals("Dezember 2026", MemoryFormat.monthHeading(2026, Month.DECEMBER, Locale.GERMANY))
    }

    @Test
    fun aFullDateCarriesTheYear() {
        val full = MemoryFormat.full(LocalDate.of(2026, 12, 6), Locale.US)
        assertEquals(true, full.contains("2026") && full.contains("6"))
    }
}
