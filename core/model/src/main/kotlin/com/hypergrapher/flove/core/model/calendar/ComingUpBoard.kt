package com.hypergrapher.flove.core.model.calendar

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** How many ordinary events Home lists under the main card. */
const val HOME_COMING_UP_MAX = 3

/** How far ahead Home always shows birthdays and the anniversary: three months. */
const val HOME_OCCASION_DAYS = 92L

/** How far ahead Home reads events: past a year, so "the next three" has something even in a quiet calendar. */
const val HOME_RANGE_DAYS = 400L

/** Home's "Coming up" (D-208): the next time together, the next events, and birthdays and the anniversary. */
data class ComingUpBoard(
    val main: NextTogether? = null,
    val events: List<EventOccurrence> = emptyList(),
    val occasions: List<EventOccurrence> = emptyList(),
) {
    val isEmpty: Boolean get() = main == null && events.isEmpty() && occasions.isEmpty()
}

/**
 * Picks what Home shows at [now], in the couple's [zone]. [main] is the next "together" event. Below it: the next three
 * events a person made, without the main one, and the next birthday of each and the anniversary within three months.
 * Events that are over are left out.
 */
fun comingUpBoard(
    main: NextTogether?,
    occurrences: List<EventOccurrence>,
    now: Instant,
    zone: ZoneId,
): ComingUpBoard {
    val today = now.atZone(zone).toLocalDate()
    val shownMain = main?.takeUnless { it.isOver(now, zone) }
    val mainDay = shownMain?.startsAt?.atZone(zone)?.toLocalDate()
    val ahead =
        occurrences
            .filterNot { it.event.hidden || it.isOver(now, zone) }
            .filterNot { it.event.id == shownMain?.eventId && it.day == mainDay }
            .sortedWith(compareBy<EventOccurrence> { it.day }.thenBy { it.startsAt })
    return ComingUpBoard(
        main = shownMain,
        events = ahead.filterNot { it.event.auto }.take(HOME_COMING_UP_MAX),
        occasions =
            ahead
                .filter { it.event.auto && ChronoUnit.DAYS.between(today, it.day) <= HOME_OCCASION_DAYS }
                .distinctBy { it.event.id },
    )
}

/** The same end as [NextTogether.overAt]: an all-day event lasts its day, one without an end two hours. */
private fun EventOccurrence.isOver(
    now: Instant,
    zone: ZoneId,
): Boolean =
    if (event.allDay) {
        day.isBefore(now.atZone(zone).toLocalDate())
    } else {
        NextTogether(event.id, event.title, event.kind, false, startsAt, endsAt).isOver(now, zone)
    }
