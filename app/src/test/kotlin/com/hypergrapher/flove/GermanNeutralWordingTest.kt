package com.hypergrapher.flove

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Review M09 M5: the partner's gender is not known, so the German texts of the Tonight ritual and its notifications
 * never use a gendered pronoun for the partner ("seine", "ihre", ...). They use the name or "dein Gegenüber".
 */
class GermanNeutralWordingTest {
    private val gendered = Regex("""\b(seine[mnrs]?|ihre[mnrs]?)\b""")

    private fun strings(path: String): Map<String, String> {
        val file = File("..", path)
        val tag = Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        return tag.findAll(file.readText()).associate { it.groupValues[1] to it.groupValues[2] }
    }

    @Test
    fun theRitualAndItsNotificationsAreNeutral() {
        val files =
            mapOf(
                "feature/rituals/src/main/res/values-de/strings.xml" to null,
                "core/notifications/src/main/res/values-de/strings.xml" to
                    setOf(
                        "notif_mood_set_body",
                        "notif_day_rated_body",
                        "notif_appreciation_sent_body",
                        "notif_nudge_sent_body",
                    ),
                "feature/home/src/main/res/values-de/strings.xml" to
                    setOf(
                        "notif_settings_type_mood_set",
                        "notif_settings_type_day_rated",
                        "notif_settings_type_appreciation_sent",
                        "notif_settings_type_nudge_sent",
                    ),
            )
        val offenders = mutableListOf<String>()
        for ((path, keys) in files) {
            strings(path).forEach { (key, text) ->
                if ((keys == null || key in keys) && gendered.containsMatchIn(text)) offenders += "$path $key: $text"
            }
        }
        assertTrue("gendered wording: $offenders", offenders.isEmpty())
    }
}
