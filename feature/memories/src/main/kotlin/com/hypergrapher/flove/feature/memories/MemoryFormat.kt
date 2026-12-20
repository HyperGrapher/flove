package com.hypergrapher.flove.feature.memories

import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The dates of memories: short ("Dec 6"), full ("Dec 6, 2026") and the month heading ("December 2026"). */
internal object MemoryFormat {
    fun monthDay(
        day: LocalDate,
        locale: Locale,
    ): String = day.format(DateTimeFormatter.ofPattern("MMM d", locale))

    fun full(
        day: LocalDate,
        locale: Locale,
    ): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(day)

    fun monthHeading(
        year: Int,
        month: Month,
        locale: Locale,
    ): String = DateTimeFormatter.ofPattern("MMMM yyyy", locale).format(LocalDate.of(year, month, 1))
}
