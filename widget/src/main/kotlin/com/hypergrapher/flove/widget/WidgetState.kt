package com.hypergrapher.flove.widget

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hypergrapher.flove.core.model.widget.WidgetStyle
import java.time.Duration
import java.time.Instant

/** What Glance keeps for one placed widget: its style, and for a few seconds what became of a tapped heart. */
data class WidgetState(
    val style: WidgetStyle = WidgetStyle.Love,
    val note: NudgeNote? = null,
    val noteUntil: Long = 0,
) {
    fun noteAt(now: Instant): NudgeNote? = note?.takeIf { now.toEpochMilli() < noteUntil }

    companion object {
        private val STYLE = stringPreferencesKey("style")
        private val NOTE = stringPreferencesKey("note")
        private val UNTIL = longPreferencesKey("note_until")

        /** Longer than the request may take, so a killed process never leaves "On its way" behind. */
        private val SENDING = Duration.ofSeconds(12)
        private val SHOWN = Duration.ofSeconds(4)

        fun of(prefs: Preferences) =
            WidgetState(
                WidgetStyle.ofKey(prefs[STYLE]),
                prefs[NOTE]?.let { name -> NudgeNote.entries.firstOrNull { it.name == name } },
                prefs[UNTIL] ?: 0,
            )

        fun MutablePreferences.choose(style: WidgetStyle) {
            this[STYLE] = style.key
        }

        fun MutablePreferences.show(
            note: NudgeNote,
            now: Instant,
        ) {
            this[NOTE] = note.name
            this[UNTIL] = now.plus(if (note == NudgeNote.Sending) SENDING else SHOWN).toEpochMilli()
        }
    }
}
