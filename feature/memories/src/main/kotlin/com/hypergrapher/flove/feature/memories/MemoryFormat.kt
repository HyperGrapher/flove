package com.hypergrapher.flove.feature.memories

import android.text.format.DateFormat
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The dates of memories: short ("Dec 6"), full ("Dec 6, 2026") and the month heading ("December 2026"). */
internal object MemoryFormat {
    /**
     * "Dec 19" in English, "19. Dez." in German: the pattern comes from the language's own order of month and day
     * (review M11 M7), not a fixed "MMM d".
     */
    fun monthDay(
        day: LocalDate,
        locale: Locale,
    ): String = day.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale))

    fun full(
        day: LocalDate,
        locale: Locale,
    ): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(day)

    fun monthHeading(
        year: Int,
        month: Month,
        locale: Locale,
    ): String =
        DateTimeFormatter
            .ofPattern(DateFormat.getBestDateTimePattern(locale, "yMMMM"), locale)
            .format(LocalDate.of(year, month, 1))
}
