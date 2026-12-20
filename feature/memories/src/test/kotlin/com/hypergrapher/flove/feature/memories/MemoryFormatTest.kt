package com.hypergrapher.flove.feature.memories

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.Month
import java.util.Locale

class MemoryFormatTest {
    @Test
    fun aShortDateIsMonthAndDay() {
        assertEquals("Dec 6", MemoryFormat.monthDay(LocalDate.of(2026, 12, 6), Locale.US))
        assertEquals("Dez. 6", MemoryFormat.monthDay(LocalDate.of(2026, 12, 6), Locale.GERMANY))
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
