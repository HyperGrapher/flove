package com.hypergrapher.flove.feature.feed

import android.content.Context
import android.text.format.DateFormat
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
    val text =
        when {
            what == "together_since" -> {
                if (mine) R.string.feed_settings_since_mine else R.string.feed_settings_since
            }

            what == "timezone" && value != null -> {
                if (mine) R.string.feed_settings_zone_to_mine else R.string.feed_settings_zone_to
            }

            what == "timezone" -> {
                if (mine) R.string.feed_settings_zone_mine else R.string.feed_settings_zone
            }

            value != null -> {
                if (mine) R.string.feed_settings_day_at_mine else R.string.feed_settings_day_at
            }

            else -> {
                if (mine) R.string.feed_settings_day_mine else R.string.feed_settings_day
            }
        }
    val args = listOfNotNull(name.takeUnless { mine }, value).toTypedArray()
    return context.getString(text, *args)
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
