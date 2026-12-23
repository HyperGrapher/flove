package com.hypergrapher.flove.feature.feed

import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.StringRes
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Which of the settings we share was changed (M17), and to what (review M17 L6). */
internal fun settingsText(
    context: Context,
    mine: Boolean,
    name: String,
    what: String?,
    minutes: Int? = null,
    timezone: String? = null,
): String {
    // the new value, when the row carries one
    val value =
        when (what) {
            "together_since" -> null
            "timezone" -> timezone?.substringAfterLast('/')?.replace('_', ' ')
            else -> minutes?.let { timeOfDay(context, it) }
        }
    val text = settingsString(mine, what, value != null)
    return when {
        mine && value == null -> context.getString(text)
        mine -> context.getString(text, value)
        value == null -> context.getString(text, name)
        else -> context.getString(text, name, value)
    }
}

@StringRes
private fun settingsString(
    mine: Boolean,
    what: String?,
    named: Boolean,
): Int {
    val (own, theirs) =
        when {
            what == "together_since" -> R.string.feed_settings_since_mine to R.string.feed_settings_since
            what == "timezone" && named -> R.string.feed_settings_zone_to_mine to R.string.feed_settings_zone_to
            what == "timezone" -> R.string.feed_settings_zone_mine to R.string.feed_settings_zone
            named -> R.string.feed_settings_day_at_mine to R.string.feed_settings_day_at
            else -> R.string.feed_settings_day_mine to R.string.feed_settings_day
        }
    return if (mine) own else theirs
}

/** In the phone's 12 or 24 hour format. */
private fun timeOfDay(
    context: Context,
    minutes: Int,
): String {
    val locale = context.resources.configuration.locales[0]
    val skeleton = if (DateFormat.is24HourFormat(context)) "Hm" else "hm"
    val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
    return LocalTime.ofSecondOfDay(minutes * SECONDS_PER_MINUTE).format(DateTimeFormatter.ofPattern(pattern, locale))
}

private const val SECONDS_PER_MINUTE = 60L
