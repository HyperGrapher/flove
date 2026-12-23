package com.hypergrapher.flove.core.model.feed

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Review M08 M2: the couple's day starts at day_start in the couple's timezone, not at the phone's midnight. */
class CoupleDayTest {
    private val istanbul = ZoneId.of("Europe/Istanbul") // UTC+3 all year
    private val threeAm = 180

    @Test
    fun at0130ItIsStillYesterday() {
        val now = Instant.parse("2026-12-17T22:30:00Z") // 01:30 on the 18th in Istanbul
        assertEquals(LocalDate.of(2026, 12, 17), CoupleDay.today(now, istanbul, threeAm))
    }

    @Test
    fun at0330ItIsToday() {
        val now = Instant.parse("2026-12-18T00:30:00Z") // 03:30 on the 18th
        assertEquals(LocalDate.of(2026, 12, 18), CoupleDay.today(now, istanbul, threeAm))
    }

    @Test
    fun zeroDayStartIsTheCalendarDayAndBadZoneFallsBack() {
        val now = Instant.parse("2026-12-17T22:30:00Z")
        assertEquals(LocalDate.of(2026, 12, 18), CoupleDay.today(now, istanbul, 0))
        assertEquals(ZoneId.systemDefault(), CoupleDay.zoneOf("Not/AZone"))
    }

    /** Changed on the 23rd from midnight to 6:00: the 23rd runs on until 6:00 on the 24th (D-254). */
    @Test
    fun aLaterDayStartMakesTheRunningDayLonger() {
        val from = Instant.parse("2026-12-24T03:00:00Z")
        val rule = DayRule(istanbul, 0, PendingDayRule(istanbul, 360, from, LocalDate.of(2026, 12, 23)))
        val twoAm = Instant.parse("2026-12-23T23:00:00Z")
        assertEquals(LocalDate.of(2026, 12, 23), CoupleDay.today(twoAm, rule))
        assertEquals(from, CoupleDay.nextStart(twoAm, rule))
        assertEquals(LocalDate.of(2026, 12, 23), CoupleDay.today(from.minusSeconds(1), rule))
        assertEquals(LocalDate.of(2026, 12, 24), CoupleDay.today(from, rule))
        assertEquals(Instant.parse("2026-12-25T03:00:00Z"), CoupleDay.nextStart(from, rule))
    }

    @Test
    fun withoutAChangeTheNextDayStartsAtTheUsualTime() {
        val now = Instant.parse("2026-12-18T00:30:00Z")
        assertEquals(Instant.parse("2026-12-19T00:00:00Z"), CoupleDay.nextStart(now, DayRule(istanbul, threeAm)))
    }
}
