package com.hypergrapher.flove.feature.feed

import android.content.Context

/** Which of the settings we share was changed (M17). */
internal fun settingsText(
    context: Context,
    mine: Boolean,
    name: String,
    what: String?,
): String {
    val text =
        when (what) {
            "together_since" -> if (mine) R.string.feed_settings_since_mine else R.string.feed_settings_since
            "timezone" -> if (mine) R.string.feed_settings_zone_mine else R.string.feed_settings_zone
            else -> if (mine) R.string.feed_settings_day_mine else R.string.feed_settings_day
        }
    return if (mine) context.getString(text) else context.getString(text, name)
}
