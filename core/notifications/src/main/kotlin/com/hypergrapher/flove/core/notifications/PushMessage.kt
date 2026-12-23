package com.hypergrapher.flove.core.notifications

import com.hypergrapher.flove.core.model.OpenLinks
import com.hypergrapher.flove.core.model.OpenTarget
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
    /** Shown without sound or banner: a reminder that fell in quiet hours (D-207). */
    val quiet: Boolean = false,
) {
    /** The feed type to fetch for: a silent `refresh` (M18) carries it in its arguments. */
    val syncType: String get() = if (type == REFRESH) args["type"] ?: type else type

    /**
     * A silent `refresh` only keeps widgets fresh: without one on the home screen there is nothing to do (review M18
     * M1). The server holds these back too; this covers the moment before it has heard, and an account's other phone.
     */
    fun wakesFor(widgetsPlaced: Boolean): Boolean = type != REFRESH || widgetsPlaced

    private companion object {
        const val REFRESH = "refresh"
    }
}

object PushMessages {
    private val REQUIRED = listOf("event_id", "type", "title_key", "body_key")

    /** Null when the data lacks what a notification needs (event, type or keys); such a push is ignored. */
    fun parse(
        data: Map<String, String>,
        collapseKey: String? = null,
    ): PushMessage? {
        val fields = REQUIRED.associateWith { key -> data[key]?.takeIf { it.isNotBlank() }.orEmpty() }
        if (fields.values.any { it.isEmpty() }) return null
        val link = data["open"]?.takeIf { it.isNotBlank() }
        return PushMessage(
            eventId = fields.getValue("event_id"),
            type = fields.getValue("type"),
            titleKey = fields.getValue("title_key"),
            bodyKey = fields.getValue("body_key"),
            args = parseArgs(data["args"]),
            openLink = link,
            open = OpenLinks.parse(link),
            silent = data["silent"] == "true",
            collapseKey = collapseKey,
            quiet = data["quiet"] == "true",
        )
    }

    /** `args` is a JSON object of strings. Anything else yields no arguments. */
    internal fun parseArgs(json: String?): Map<String, String> {
        if (json.isNullOrBlank()) return emptyMap()
        val parsed = runCatching { Json.parseToJsonElement(json) as? JsonObject }.getOrNull()
        return parsed?.mapValues { (_, value) -> (value as? JsonPrimitive)?.content.orEmpty() }.orEmpty()
    }
}
