package com.hypergrapher.flove.core.ui.songs

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.ui.R
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val MINUTES_PER_HOUR = 60

/** A time of day in [zone], as the phone's clock setting writes it: "18:30" or "6:30 PM". */
@Composable
fun clockText(
    at: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val locale = LocalConfiguration.current.locales[0]
    val pattern = if (DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm a"
    return remember(at, zone, pattern, locale) { DateTimeFormatter.ofPattern(pattern, locale).format(at.atZone(zone)) }
}

/** A day without its year ("Dec 21", "21. Dez."). */
@Composable
fun shortDayText(day: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(day, locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale).format(day)
    }
}

/** "today", "yesterday" or the day, in the phone's zone. */
@Composable
fun dayText(
    at: Instant,
    now: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val day = at.atZone(zone).toLocalDate()
    val today = now.atZone(zone).toLocalDate()
    return when (day) {
        today -> stringResource(R.string.song_today)
        today.minusDays(1) -> stringResource(R.string.song_yesterday)
        else -> shortDayText(day)
    }
}

/** "just now" in the first minute, "40 min ago", "2 h ago" on the same day, then the day. */
@Composable
fun agoText(
    at: Instant,
    now: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val minutes = Duration.between(at, now).toMinutes()
    val sameDay = at.atZone(zone).toLocalDate() == now.atZone(zone).toLocalDate()
    return when {
        minutes < 1 -> stringResource(R.string.song_just_now)
        minutes < MINUTES_PER_HOUR -> stringResource(R.string.song_minutes_ago, minutes.toInt())
        sameDay -> stringResource(R.string.song_hours_ago, (minutes / MINUTES_PER_HOUR).toInt())
        else -> dayText(at, now, zone)
    }
}

private const val SECOND_MS = 1000L
private const val MINUTE_S = 60

/** "1:24". */
fun timeText(ms: Long): String {
    val seconds = ms / SECOND_MS
    return "${seconds / MINUTE_S}:${(seconds % MINUTE_S).toString().padStart(2, '0')}"
}
