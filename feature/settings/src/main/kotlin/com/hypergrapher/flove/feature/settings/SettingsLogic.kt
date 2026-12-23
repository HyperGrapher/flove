package com.hypergrapher.flove.feature.settings

import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The rules of the settings that need no phone. */
internal object SettingsLogic {
    private val spaces = Regex("\\s+")

    /** "Type Deniz to confirm": upper and lower case and spaces around it don't matter. */
    fun confirms(
        typed: String,
        name: String,
    ): Boolean = clean(name).isEmpty() || clean(typed) == clean(name)

    private fun clean(text: String): String =
        Normalizer
            .normalize(text, Normalizer.Form.NFC)
            .trim()
            .replace(spaces, " ")
            .lowercase(Locale.ROOT)

    /** "Istanbul" for Europe/Istanbul. */
    fun city(zone: ZoneId): String = zone.id.substringAfterLast('/').replace('_', ' ')

    /** "Fri 18 Dec" in the app's language: when a new day start begins to count. */
    fun dayOf(
        at: Instant,
        zone: ZoneId,
    ): String = at.atZone(zone).toLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

    /** The name of the exported file. */
    fun exportName(
        now: Instant,
        zone: ZoneId,
    ): String = "flove-export-${now.atZone(zone).toLocalDate()}.json"
}
