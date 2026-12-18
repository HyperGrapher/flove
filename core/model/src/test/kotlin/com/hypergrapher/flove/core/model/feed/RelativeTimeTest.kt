package com.hypergrapher.flove.core.model.feed

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Review M08 M5: the steps of the row time; the EN and DE words are checked in the feed module. */
class RelativeTimeTest {
    private val zone = ZoneId.of("UTC")
    private val now = Instant.parse("2026-12-17T14:00:00Z")

    private fun at(text: String) = RelativeTime.of(now, Instant.parse(text), zone)

    @Test
    fun underAMinuteIsNow() {
        assertEquals(RelativeTime.Now, at("2026-12-17T13:59:30Z"))
        assertEquals(RelativeTime.Now, at("2026-12-17T14:05:00Z")) // clock skew
    }

    @Test
    fun minutesThenHours() {
        assertEquals(RelativeTime.Minutes(5), at("2026-12-17T13:55:00Z"))
        assertEquals(RelativeTime.Minutes(59), at("2026-12-17T13:01:00Z"))
        assertEquals(RelativeTime.Hours(2), at("2026-12-17T12:00:00Z"))
        assertEquals(RelativeTime.Hours(13), at("2026-12-17T00:30:00Z"))
    }

    @Test
    fun yesterdayThenTheDate() {
        assertEquals(RelativeTime.Yesterday(LocalTime.of(21, 40)), at("2026-12-16T21:40:00Z"))
        assertEquals(
            RelativeTime.OnDate(LocalDate.of(2026, 12, 8), LocalTime.of(9, 5)),
            at("2026-12-08T09:05:00Z"),
        )
    }
}
