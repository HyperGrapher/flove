package com.hypergrapher.flove.feature.us

import com.hypergrapher.flove.core.designsystem.StreakDayState
import com.hypergrapher.flove.core.designsystem.StreakWeekDay
import com.hypergrapher.flove.core.model.streak.StreakDayStatus
import com.hypergrapher.flove.core.model.streak.StreakState
import com.hypergrapher.flove.core.model.streak.StreakToday
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/** What the streak card says under its title (the sentence depends on who has acted today). */
enum class StreakHint {
    /** Nobody has acted yet: the standing line from the mockup. */
    Keep,

    /** I acted; the partner has not. */
    WaitingForPartner,

    /** The partner acted; I have not. */
    WaitingForMe,

    /** Today counts. */
    Counted,
}

/** Pure rules of the Us tab: kept apart from the screen so they can be tested on the JVM. */
object UsLogic {
    /** The week strip, oldest day first, with each day's letter from [letter] (the locale's narrow day name). */
    fun week(
        state: StreakState,
        letter: (LocalDate) -> String = ::narrowDayName,
    ): List<StreakWeekDay> =
        state.days.map { day ->
            StreakWeekDay(letter(day.day), dayState(day.day, day.status, state.today.day))
        }

    /**
     * How one day shows: a settled status as it is; today while it is still open; any other open day as missed (it was
     * not counted and nothing was frozen).
     */
    fun dayState(
        day: LocalDate,
        status: StreakDayStatus?,
        today: LocalDate,
    ): StreakDayState =
        when (status) {
            StreakDayStatus.Done -> StreakDayState.Done
            StreakDayStatus.Frozen -> StreakDayState.Frozen
            StreakDayStatus.Missed -> StreakDayState.Missed
            null -> if (day == today) StreakDayState.Today else StreakDayState.Missed
        }

    fun hint(today: StreakToday): StreakHint =
        when {
            today.done -> StreakHint.Counted
            today.meDone -> StreakHint.WaitingForPartner
            today.partnerDone -> StreakHint.WaitingForMe
            else -> StreakHint.Keep
        }

    /** The first letter of the weekday in [locale], as the week strip shows it ("M", "T", ... in English). */
    fun narrowDayName(
        day: LocalDate,
        locale: Locale = Locale.getDefault(),
    ): String = day.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)

    /**
     * A note's day: the weekday name for the last six days ("Saturday"), then the localized date. [today] is the couple
     * day, so a note from last night still reads as today's weekday.
     */
    fun noteDayLabel(
        day: LocalDate,
        today: LocalDate,
        locale: Locale = Locale.getDefault(),
    ): String {
        val age = today.toEpochDay() - day.toEpochDay()
        return if (age in 0..RECENT_DAYS) {
            day.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
        } else {
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(day)
        }
    }

    private const val RECENT_DAYS = 6L
}
