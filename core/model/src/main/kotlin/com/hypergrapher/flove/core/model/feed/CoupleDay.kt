package com.hypergrapher.flove.core.model.feed

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The couple's day: it starts [dayStartMinutes] after midnight in the couple's timezone (docs/design/01-architecture.md
 * §4.4), so at 01:30 with a 03:00 day start it is still yesterday. One rule for Home, the feed and its time ranges
 * (review M08 M2).
 */
object CoupleDay {
    fun today(
        now: Instant,
        zone: ZoneId,
        dayStartMinutes: Int,
    ): LocalDate = now.atZone(zone).minusMinutes(dayStartMinutes.toLong()).toLocalDate()

    /** The zone from the couple row; a damaged id falls back to the phone's zone instead of crashing. */
    fun zoneOf(timezone: String?): ZoneId =
        timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
}
