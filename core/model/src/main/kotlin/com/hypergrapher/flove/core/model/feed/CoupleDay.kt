package com.hypergrapher.flove.core.model.feed

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The rule that starts at [from]; until then the day [day] runs on, however long that is (D-254). */
data class PendingDayRule(
    val zone: ZoneId,
    val dayStart: Int,
    val from: Instant,
    val day: LocalDate,
)

/** When the couple's day starts: minutes after midnight in a zone, and a change that is on its way. */
data class DayRule(
    val zone: ZoneId,
    val dayStart: Int,
    val pending: PendingDayRule? = null,
)

/**
 * The couple's day: it starts [dayStartMinutes] after midnight in the couple's timezone (docs/design/01-architecture.md
 * §4.4), so at 01:30 with a 03:00 day start it is still yesterday. One rule for Home, the feed and its time ranges
 * (review M08 M2).
 */
object CoupleDay {
    /** The same rule as the server's `couple_day_at`: a changed rule never shortens, repeats or skips a day. */
    fun today(
        now: Instant,
        rule: DayRule,
    ): LocalDate {
        val pending = rule.pending ?: return today(now, rule.zone, rule.dayStart)
        return if (now.isBefore(pending.from)) {
            minOf(today(now, rule.zone, rule.dayStart), pending.day)
        } else {
            today(now, pending.zone, pending.dayStart)
        }
    }

    /** When the next day starts (the server's `couple_next_day_start_at`). */
    fun nextStart(
        now: Instant,
        rule: DayRule,
    ): Instant {
        val day = today(now, rule)
        val pending = rule.pending
        return when {
            pending == null || (now.isBefore(pending.from) && day != pending.day) -> {
                startOf(day.plusDays(1), rule.zone, rule.dayStart)
            }

            now.isBefore(pending.from) -> {
                pending.from
            }

            else -> {
                startOf(day.plusDays(1), pending.zone, pending.dayStart)
            }
        }
    }

    private fun startOf(
        day: LocalDate,
        zone: ZoneId,
        dayStartMinutes: Int,
    ): Instant = day.atStartOfDay(zone).plusMinutes(dayStartMinutes.toLong()).toInstant()

    fun today(
        now: Instant,
        zone: ZoneId,
        dayStartMinutes: Int,
    ): LocalDate = now.atZone(zone).minusMinutes(dayStartMinutes.toLong()).toLocalDate()

    /** The zone from the couple row; a damaged id falls back to the phone's zone instead of crashing. */
    fun zoneOf(timezone: String?): ZoneId =
        timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
}
