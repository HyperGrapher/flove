package com.hypergrapher.flove.core.model.feed

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * How old a feed row is, in the steps of docs/design/05-feed.md §2: "now", "5 min", "2 h", "Yesterday 21:40", then the
 * date. The words come from string resources (EN and DE); this class only decides the step (review M08 M5).
 */
sealed interface RelativeTime {
    data object Now : RelativeTime

    data class Minutes(
        val count: Int,
    ) : RelativeTime

    data class Hours(
        val count: Int,
    ) : RelativeTime

    data class Yesterday(
        val time: LocalTime,
    ) : RelativeTime

    data class OnDate(
        val date: LocalDate,
        val time: LocalTime,
    ) : RelativeTime

    companion object {
        private const val MINUTES_PER_HOUR = 60

        /** [zone] is the phone's zone: the times shown are the user's wall clock. A time in the future reads as now. */
        fun of(
            now: Instant,
            then: Instant,
            zone: ZoneId,
        ): RelativeTime {
            val age = Duration.between(then, now)
            val minutes = age.toMinutes()
            val local = then.atZone(zone)
            val today = now.atZone(zone).toLocalDate()
            return when {
                age.isNegative || minutes < 1 -> Now
                minutes < MINUTES_PER_HOUR -> Minutes(minutes.toInt())
                local.toLocalDate() == today -> Hours(age.toHours().toInt())
                local.toLocalDate() == today.minusDays(1) -> Yesterday(local.toLocalTime())
                else -> OnDate(local.toLocalDate(), local.toLocalTime())
            }
        }
    }
}
