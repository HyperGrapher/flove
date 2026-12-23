package com.hypergrapher.flove.core.model.calendar

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale

/** The longest title and notes an event keeps (the server enforces the same, docs/design/02-backend.md 4.9). */
const val EVENT_TITLE_MAX = 80
const val EVENT_NOTES_MAX = 1000

/** The reminders a timed event may have, in minutes before its start (the editor's choices, D-180). */
val REMINDER_OFFSETS: List<Int> = listOf(0, 10, 30, 60, 120, 1440)

/** An all-day event's reminders count back from its local midnight: 9:00 on the day and 9:00 the day before (M1). */
const val ALL_DAY_REMINDER_ON_DAY = -540
const val ALL_DAY_REMINDER_DAY_BEFORE = 900
val ALL_DAY_REMINDER_OFFSETS: List<Int> = listOf(ALL_DAY_REMINDER_ON_DAY, ALL_DAY_REMINDER_DAY_BEFORE)

/** The reminders the editor offers for an all-day or a timed event. */
fun reminderOffsets(allDay: Boolean): List<Int> = if (allDay) ALL_DAY_REMINDER_OFFSETS else REMINDER_OFFSETS

const val EVENT_REMINDERS_MAX = 6

/** The longest range one calendar request may ask for (the server limit). */
const val CALENDAR_RANGE_MAX_DAYS = 800L

/** What an event is. Birthdays and the anniversary are made by the couple's data, so the editor does not offer them. */
enum class EventKind(
    val key: String,
) {
    Date("date"),
    Plan("plan"),
    Trip("trip"),
    Birthday("birthday"),
    Anniversary("anniversary"),
    Other("other"),
    ;

    companion object {
        fun fromKey(key: String?): EventKind = entries.firstOrNull { it.key == key } ?: Other
    }
}

/** The kinds the editor offers. */
val PICKABLE_EVENT_KINDS: List<EventKind> = listOf(EventKind.Date, EventKind.Plan, EventKind.Trip, EventKind.Other)

enum class Recurrence(
    val key: String,
) {
    None("none"),
    Weekly("weekly"),
    Monthly("monthly"),
    Yearly("yearly"),
    ;

    companion object {
        fun fromKey(key: String?): Recurrence = entries.firstOrNull { it.key == key } ?: None
    }
}

/**
 * Who is in an event, seen by its creator: [Me] is the creator alone, [Partner] is the other one alone, [Both] is
 * both of them. The people who look at it see the same event with the two swapped (see [attendanceFor]).
 */
enum class Attendees(
    val key: String,
) {
    Me("me"),
    Partner("partner"),
    Both("both"),
    ;

    companion object {
        fun fromKey(key: String?): Attendees = entries.firstOrNull { it.key == key } ?: Both
    }
}

/** Who is in an event, from the point of view of one person of the couple. */
data class Attendance(
    val me: Boolean,
    val partner: Boolean,
)

/** Who is in the event, for the person looking at it; [creatorIsMe] says whether that person created it. */
fun Attendees.attendanceFor(creatorIsMe: Boolean): Attendance {
    val creatorAttends = this == Attendees.Me || this == Attendees.Both
    val otherAttends = this == Attendees.Partner || this == Attendees.Both
    return if (creatorIsMe) {
        Attendance(me = creatorAttends, partner = otherAttends)
    } else {
        Attendance(me = otherAttends, partner = creatorAttends)
    }
}

enum class EventAnswer(
    val key: String,
) {
    Yes("yes"),
    Maybe("maybe"),
    No("no"),
    ;

    companion object {
        fun fromKey(key: String?): EventAnswer? = entries.firstOrNull { it.key == key }
    }
}

/** An event without its times: what the calendar, the detail and the feed show. */
data class CalendarEvent(
    val id: String,
    val title: String,
    val notes: String?,
    val kind: EventKind,
    val allDay: Boolean,
    val together: Boolean,
    val recurrence: Recurrence,
    val who: Attendees,
    val reminders: List<Int>,
    /** A birthday or the anniversary: made by the couple's data, never edited, only hidden. */
    val auto: Boolean,
    val personId: String?,
    /** The creator, or null for an automatic event (nobody owns it). */
    val createdBy: String?,
    val hidden: Boolean,
    val myResponse: EventAnswer?,
    val partnerResponse: EventAnswer?,
) {
    /** Who is in this event, for [me]. An automatic event is for both of us. */
    fun attendanceFor(me: String): Attendance = who.attendanceFor(creatorIsMe = createdBy == me)

    /** Whether [me] is asked to answer it (an attendee, but not the creator, and not an automatic event). */
    fun asksMeToAnswer(me: String): Boolean = createdBy != null && createdBy != me && attendanceFor(me).me
}

/** A birthday or the anniversary one of us took off the calendar (M17). [day] is its first day. */
data class HiddenEvent(
    val id: String,
    val kind: EventKind,
    /** The person's name for a birthday. */
    val title: String,
    val personId: String?,
    val day: LocalDate,
)

/** The next event flagged "We'll be together": what the Home countdown and the calendar card show. */
data class NextTogether(
    val eventId: String,
    val title: String,
    val kind: EventKind,
    val allDay: Boolean,
    val startsAt: Instant,
    val endsAt: Instant? = null,
) {
    /**
     * When it is past (H2, D-209): a timed event at its end, or as soon as it starts when it has none; an all-day
     * event at the end of its day.
     */
    fun overAt(zone: ZoneId): Instant =
        if (allDay) {
            startsAt
                .atZone(zone)
                .toLocalDate()
                .plusDays(1)
                .atStartOfDay(zone)
                .toInstant()
        } else {
            endsAt ?: startsAt
        }

    fun isOver(
        now: Instant,
        zone: ZoneId,
    ): Boolean = !now.isBefore(overAt(zone))
}

/** An event on one day. A recurring event has one occurrence per day it happens on. */
data class EventOccurrence(
    val event: CalendarEvent,
    val day: LocalDate,
    val startsAt: Instant,
    val endsAt: Instant?,
) {
    /** Whether it is past, by the same rule as [NextTogether.overAt]; an all-day event lasts its [day]. */
    fun isOver(
        now: Instant,
        zone: ZoneId,
    ): Boolean =
        if (event.allDay) {
            day.isBefore(now.atZone(zone).toLocalDate())
        } else {
            !now.isBefore(endsAt ?: startsAt)
        }
}

/** The start and end of one occurrence of an event. */
data class OccurrenceTimes(
    val startsAt: Instant,
    val endsAt: Instant?,
)

/**
 * One event in full: the base times (the first occurrence) are what the editor edits. [next] is the next occurrence
 * from today, or null when none is left.
 */
data class EventSnapshot(
    val event: CalendarEvent,
    val startsAt: Instant,
    val endsAt: Instant?,
    val next: OccurrenceTimes? = null,
) {
    /**
     * The times the detail shows (H1): those of the occurrence on [day] when the event happens then, otherwise the next
     * occurrence from today, otherwise the base. The local time of day and the length are kept.
     */
    fun shownTimes(
        day: LocalDate?,
        zone: ZoneId,
    ): OccurrenceTimes {
        val base = startsAt.atZone(zone)
        if (day == null || !event.recurrence.fallsOn(base.toLocalDate(), day)) {
            return next ?: OccurrenceTimes(startsAt, endsAt)
        }
        val start = ZonedDateTime.of(day, base.toLocalTime(), zone).toInstant()
        return OccurrenceTimes(start, endsAt?.let { start.plus(Duration.between(startsAt, it)) })
    }
}

/**
 * Whether an event that started on [base] happens on [day], the way the server expands it: a month without the day of
 * the month takes its last day.
 */
fun Recurrence.fallsOn(
    base: LocalDate,
    day: LocalDate,
): Boolean {
    if (day.isBefore(base)) return false
    val dayOfMonth = minOf(base.dayOfMonth, day.lengthOfMonth())
    return when (this) {
        Recurrence.None -> day == base
        Recurrence.Weekly -> ChronoUnit.DAYS.between(base, day) % DAYS_IN_WEEK == 0L
        Recurrence.Monthly -> day.dayOfMonth == dayOfMonth
        Recurrence.Yearly -> day.month == base.month && day.dayOfMonth == dayOfMonth
    }
}

/** How many events "Coming up" shows. */
const val COMING_UP_MAX = 3

/** How far ahead "Coming up" looks. */
const val COMING_UP_DAYS = 90L

/** The next occurrences after [today], soonest first, for the "Coming up" list. */
fun comingUp(
    occurrences: List<EventOccurrence>,
    today: LocalDate,
): List<EventOccurrence> =
    occurrences
        .filter { it.day.isAfter(today) }
        .sortedWith(compareBy<EventOccurrence> { it.day }.thenBy { it.startsAt })
        .take(COMING_UP_MAX)

/** What the editor sends. [endsAt] is null for an all-day event and for an event without an end. */
data class EventDraft(
    val title: String,
    val notes: String,
    val allDay: Boolean,
    val startsAt: Instant,
    val endsAt: Instant?,
    val kind: EventKind,
    val together: Boolean,
    val recurrence: Recurrence,
    val who: Attendees,
    val reminders: List<Int>,
) {
    /** The title as the server keeps it (trimmed). */
    val cleanTitle: String get() = title.trim()

    /** The notes as the server keeps them, or null when blank. */
    val cleanNotes: String? get() = notes.trim().ifEmpty { null }

    /** Every rule the editor checks, in the order the form shows them. Empty means the draft can be saved. */
    fun problems(): Set<DraftProblem> =
        buildSet {
            val title = cleanTitle
            if (title.isEmpty()) add(DraftProblem.TitleMissing)
            if (title.length > EVENT_TITLE_MAX) add(DraftProblem.TitleTooLong)
            if (notes.trim().length > EVENT_NOTES_MAX) add(DraftProblem.NotesTooLong)
            if (!allDay && endsAt != null && !endsAt.isAfter(startsAt)) add(DraftProblem.EndNotAfterStart)
            if (reminders.size > EVENT_REMINDERS_MAX || reminders.any { it !in reminderOffsets(allDay) }) {
                add(DraftProblem.Reminders)
            }
        }
}

enum class DraftProblem {
    TitleMissing,
    TitleTooLong,
    NotesTooLong,
    EndNotAfterStart,
    Reminders,
}

/** The editor's starting values for a new event (the next full hour, in the couple's time zone). */
fun defaultStart(
    now: Instant,
    zone: ZoneId,
): Instant {
    val local = now.atZone(zone)
    return local
        .plusHours(1)
        .withMinute(0)
        .withSecond(0)
        .withNano(0)
        .toInstant()
}

/**
 * The first day of the week for a locale: Sunday in English, Monday in German. A language without a region ("de")
 * takes the region it is usually spoken in, so the answer does not depend on the platform's locale data.
 */
fun weekStartFor(locale: Locale): DayOfWeek {
    val withRegion =
        if (locale.country.isEmpty()) {
            Locale(
                locale.language,
                USUAL_REGION[locale.language].orEmpty(),
            )
        } else {
            locale
        }
    return WeekFields.of(withRegion).firstDayOfWeek
}

private val USUAL_REGION = mapOf("de" to "DE", "en" to "US")

private const val DAYS_IN_WEEK = 7
private const val SECONDS_PER_MINUTE = 60L

/** A month as rows of seven days, starting on [weekStart]; null cells fall outside the month. */
fun monthGrid(
    month: YearMonth,
    weekStart: DayOfWeek,
): List<List<LocalDate?>> {
    val first = month.atDay(1)
    val leading = (first.dayOfWeek.value - weekStart.value + DAYS_IN_WEEK) % DAYS_IN_WEEK
    val cells = mutableListOf<LocalDate?>()
    repeat(leading) { cells.add(null) }
    for (day in 1..month.lengthOfMonth()) cells.add(month.atDay(day))
    while (cells.size % DAYS_IN_WEEK != 0) cells.add(null)
    return cells.chunked(DAYS_IN_WEEK)
}

/**
 * The instant of a time of day, in minutes from midnight, on [day] in [zone]. On a daylight saving day this is the wall
 * clock time, not midnight plus that many minutes (M2).
 */
fun atMinutes(
    day: LocalDate,
    minutes: Int,
    zone: ZoneId,
): Instant =
    ZonedDateTime.of(day, LocalTime.of(minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR), zone).toInstant()

private const val MINUTES_PER_HOUR = 60

/** The countdown to the next "together" event: what the card and Home show. */
sealed interface TogetherCountdown {
    /** It has started, or it is an all-day event of today. */
    data object Today : TogetherCountdown

    /** It is on the next calendar day. */
    data object Tomorrow : TogetherCountdown

    data class Days(
        val days: Long,
    ) : TogetherCountdown

    data class Hours(
        val hours: Long,
    ) : TogetherCountdown

    data class Minutes(
        val minutes: Long,
    ) : TogetherCountdown
}

object TogetherCountdowns {
    /**
     * The countdown from [now] to [startsAt]. On a later calendar day it counts days ("Tomorrow", then 2 days and up,
     * L2); on the same day whole hours from an hour on and minutes (rounded up, never zero) below that. An event that
     * has started, or an all-day event of today, reads "Today".
     */
    fun of(
        startsAt: Instant,
        now: Instant,
        zone: ZoneId,
        allDay: Boolean,
    ): TogetherCountdown {
        val today = now.atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(today, startsAt.atZone(zone).toLocalDate())
        val left = Duration.between(now, startsAt)
        return when {
            !startsAt.isAfter(now) || (allDay && days == 0L) -> TogetherCountdown.Today
            days == 1L -> TogetherCountdown.Tomorrow
            days > 1L -> TogetherCountdown.Days(days)
            left >= Duration.ofHours(1) -> TogetherCountdown.Hours(left.toHours())
            else -> TogetherCountdown.Minutes(maxOf(1L, (left.seconds + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE))
        }
    }
}

/** Clock times for the couple's time zone, in the phone's 24 h or 12 h style. */
object EventTimes {
    /** "20:00" in 24 h, "8:00 PM" in 12 h, shown in [zone] (the couple's time zone, D-179). */
    fun clock(
        instant: Instant,
        zone: ZoneId,
        twentyFourHour: Boolean,
        locale: Locale,
    ): String {
        val pattern = if (twentyFourHour) "HH:mm" else "h:mm a"
        return instant.atZone(zone).format(DateTimeFormatter.ofPattern(pattern, locale))
    }
}

/** The state of one event row as the phone has it, for the feed's Needs you rule. */
data class EventAnswerState(
    val eventId: String,
    val createdBy: String?,
    val who: Attendees,
    val startsAt: Instant,
    val myResponse: EventAnswer?,
)

object CalendarRules {
    /**
     * How long an event still asks for an answer after it started. Only the "Needs you" rule uses it: the server takes
     * an answer at any time (L3).
     */
    val ANSWER_WINDOW: Duration = Duration.ofDays(1)

    /**
     * The events [me] is asked to answer: the partner created them, I am an attendee, I have not answered, and they
     * start no more than a day ago (D-184).
     */
    fun awaitingMyAnswer(
        states: List<EventAnswerState>,
        me: String,
        now: Instant,
    ): Set<String> =
        states
            .filter { state ->
                state.createdBy != null &&
                    state.createdBy != me &&
                    state.myResponse == null &&
                    !state.startsAt.isBefore(now.minus(ANSWER_WINDOW)) &&
                    state.who.attendanceFor(creatorIsMe = false).me
            }.map { it.eventId }
            .toSet()
}
