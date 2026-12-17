package com.hypergrapher.flove.core.notifications

import com.hypergrapher.flove.core.model.OpenLinks
import com.hypergrapher.flove.core.model.OpenTarget
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** One push as this phone reads it: keys and arguments, the text is built here (docs/design/09-notifications.md 2). */
data class PushMessage(
    val eventId: String,
    val type: String,
    val titleKey: String,
    val bodyKey: String,
    val args: Map<String, String>,
    val openLink: String?,
    val open: OpenTarget?,
    val silent: Boolean,
    val collapseKey: String?,
)

object PushMessages {
    /** Null when the data lacks what a notification needs (event, type or keys); such a push is ignored. */
    fun parse(
        data: Map<String, String>,
        collapseKey: String? = null,
    ): PushMessage? {
        val eventId = data["event_id"]?.takeIf { it.isNotBlank() } ?: return null
        val type = data["type"]?.takeIf { it.isNotBlank() } ?: return null
        val titleKey = data["title_key"]?.takeIf { it.isNotBlank() } ?: return null
        val bodyKey = data["body_key"]?.takeIf { it.isNotBlank() } ?: return null
        val link = data["open"]?.takeIf { it.isNotBlank() }
        return PushMessage(
            eventId = eventId,
            type = type,
            titleKey = titleKey,
            bodyKey = bodyKey,
            args = parseArgs(data["args"]),
            openLink = link,
            open = OpenLinks.parse(link),
            silent = data["silent"] == "true",
            collapseKey = collapseKey,
        )
    }

    /** `args` is a JSON object of strings. Anything else yields no arguments. */
    internal fun parseArgs(json: String?): Map<String, String> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            (Json.parseToJsonElement(json) as? JsonObject)
                ?.mapValues { (_, value) -> (value as? JsonPrimitive)?.content.orEmpty() }
                ?: emptyMap()
        } catch (malformed: SerializationException) {
            emptyMap()
        }
    }
}
