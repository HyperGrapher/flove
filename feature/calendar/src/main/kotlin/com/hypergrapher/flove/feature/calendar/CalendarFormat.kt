package com.hypergrapher.flove.feature.calendar

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.calendar.ALL_DAY_REMINDER_DAY_BEFORE
import com.hypergrapher.flove.core.model.calendar.ALL_DAY_REMINDER_ON_DAY
import com.hypergrapher.flove.core.model.calendar.Attendance
import com.hypergrapher.flove.core.model.calendar.CalendarEvent
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.EventTimes
import com.hypergrapher.flove.core.model.calendar.Recurrence
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** How clock times and dates read on this phone: its language and its 24 h setting (docs/design/04-screens.md). */
data class ClockStyle(
    val locale: Locale,
    val twentyFourHour: Boolean,
)

@Composable
fun rememberClockStyle(): ClockStyle {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale, context) { ClockStyle(locale, DateFormat.is24HourFormat(context)) }
}

fun monthTitle(
    month: YearMonth,
    locale: Locale,
): String =
    month.atDay(1).format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)).replaceFirstChar {
        it.titlecase(locale)
    }

fun weekdayLabel(
    day: java.time.DayOfWeek,
    locale: Locale,
): String = day.getDisplayName(TextStyle.NARROW, locale)

/** A date written the way the language does it (the German "Sa., 19. Dez." has a period after the day, L1). */
private fun localized(
    day: LocalDate,
    skeleton: String,
    locale: Locale,
): String = day.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale))

/** "Saturday, 19 December": the heading of the day list. */
fun dayHeading(
    day: LocalDate,
    locale: Locale,
): String = localized(day, "EEEEdMMMM", locale).replaceFirstChar { it.titlecase(locale) }

/** "Sat, 19 Dec": the date in a caption. */
fun shortDate(
    instant: Instant,
    zone: ZoneId,
    locale: Locale,
): String = localized(instant.atZone(zone).toLocalDate(), "EEEdMMM", locale)

/** "Thu 24": the date in the time column of "Coming up". */
fun columnDate(
    day: LocalDate,
    locale: Locale,
): String = localized(day, "EEEd", locale)

/** "19 December": how a day of the grid is read out (L12). */
fun spokenDay(
    day: LocalDate,
    locale: Locale,
): String = localized(day, "dMMMM", locale)

/** "3 Oct", with the year for a yearly event: since when an event repeats. */
fun sinceDate(
    day: LocalDate,
    withYear: Boolean,
    locale: Locale,
): String = localized(day, if (withYear) "dMMMy" else "dMMM", locale)

private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR

/** Minutes from midnight of [instant] in [zone]: the time picker's value. */
fun minutesOfDay(
    instant: Instant,
    zone: ZoneId,
): Int {
    val local = instant.atZone(zone)
    return local.hour * MINUTES_PER_HOUR + local.minute
}

fun clockTime(
    instant: Instant,
    zone: ZoneId,
    clock: ClockStyle,
): String = EventTimes.clock(instant, zone, clock.twentyFourHour, clock.locale)

/** The names of the two, for the titles of birthdays. */
data class CoupleNames(
    val myId: String?,
    val myName: String,
    val partnerName: String,
)

/**
 * The title as the calendar shows it: birthdays and the anniversary read in the phone's language. A birthday takes the
 * person's name as the profile has it now (L5); the event's own title is the fallback.
 */
@Composable
fun eventTitle(
    event: CalendarEvent,
    names: CoupleNames,
): String =
    when (event.kind) {
        EventKind.Birthday -> {
            val current =
                event.personId?.let { if (it == names.myId) names.myName else names.partnerName }.orEmpty()
            stringResource(R.string.calendar_birthday_title, current.ifBlank { event.title })
        }

        EventKind.Anniversary -> {
            stringResource(R.string.calendar_anniversary_title)
        }

        else -> {
            event.title
        }
    }

@Composable
fun kindLabel(kind: EventKind): String =
    stringResource(
        when (kind) {
            EventKind.Date -> R.string.calendar_kind_date
            EventKind.Plan -> R.string.calendar_kind_plan
            EventKind.Trip -> R.string.calendar_kind_trip
            EventKind.Birthday -> R.string.calendar_kind_birthday
            EventKind.Anniversary -> R.string.calendar_kind_anniversary
            EventKind.Other -> R.string.calendar_kind_other
        },
    )

/**
 * One colour per kind, for the dots and the bar: birthdays amber, the anniversary rose, the rest the calendar's cyan.
 */
@Composable
fun kindColor(kind: EventKind): Color =
    when (kind) {
        EventKind.Birthday -> FloveTheme.colors.amber
        EventKind.Anniversary -> FloveTheme.colors.rose
        else -> ActivityType.Calendar.color
    }

@Composable
fun recurrenceLabel(recurrence: Recurrence): String =
    stringResource(
        when (recurrence) {
            Recurrence.None -> R.string.calendar_recurrence_none
            Recurrence.Weekly -> R.string.calendar_recurrence_weekly
            Recurrence.Monthly -> R.string.calendar_recurrence_monthly
            Recurrence.Yearly -> R.string.calendar_recurrence_yearly
        },
    )

/**
 * A reminder as the editor and the detail name it: "At the start", "10 min before", "2 hours before", "1 day before".
 */
@Composable
fun reminderLabel(minutes: Int): String =
    when {
        minutes == ALL_DAY_REMINDER_ON_DAY -> {
            stringResource(R.string.calendar_reminder_on_day)
        }

        minutes == ALL_DAY_REMINDER_DAY_BEFORE -> {
            stringResource(R.string.calendar_reminder_day_before)
        }

        minutes == 0 -> {
            stringResource(R.string.calendar_reminder_at_start)
        }

        minutes < MINUTES_PER_HOUR -> {
            stringResource(R.string.calendar_reminder_minutes, minutes)
        }

        minutes < MINUTES_PER_DAY -> {
            val hours = minutes / MINUTES_PER_HOUR
            pluralStringResource(R.plurals.calendar_reminder_hours, hours, hours)
        }

        else -> {
            stringResource(R.string.calendar_reminder_day)
        }
    }

/**
 * Who is in an event, for the person looking at it: "Together", "Just me" or "Just Deniz" ("Both of us" for a birthday
 * or the anniversary).
 */
@Composable
fun attendanceLabel(
    attendance: Attendance,
    together: Boolean,
    partnerName: String,
): String =
    when {
        together -> stringResource(R.string.calendar_who_together)
        attendance.me && attendance.partner -> stringResource(R.string.calendar_who_both)
        attendance.partner -> stringResource(R.string.calendar_who_partner, partnerName)
        else -> stringResource(R.string.calendar_who_me)
    }
