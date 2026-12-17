package com.hypergrapher.flove.core.notifications

import android.content.Context
import android.content.res.Resources

/**
 * Turns a push's keys and arguments into this phone's language. The server sends `notif_*` keys only: any other key
 * (or a key this app has no text for) falls back to a generic line, so an old app never shows a raw key.
 */
class NotificationText(
    private val resources: Resources,
    private val packageName: String,
) {
    constructor(context: Context) : this(context.resources, context.packageName)

    fun title(message: PushMessage): String = resolve(message.titleKey, FALLBACK_TITLE, message.args)

    fun body(message: PushMessage): String = resolve(message.bodyKey, FALLBACK_BODY, message.args)

    private fun resolve(
        key: String,
        fallbackKey: String,
        args: Map<String, String>,
    ): String {
        val id = resourceFor(key) ?: resourceFor(fallbackKey) ?: return ""
        // every text takes the partner's name as %1$s; texts without it ignore the argument
        return resources.getString(id, args["name"].orEmpty())
    }

    private fun resourceFor(key: String): Int? {
        if (!key.startsWith(KEY_PREFIX)) return null
        return resources.getIdentifier(key, "string", packageName).takeIf { it != 0 }
    }

    companion object {
        const val KEY_PREFIX = "notif_"
        const val FALLBACK_TITLE = "notif_fallback_title"
        const val FALLBACK_BODY = "notif_fallback_body"
    }
}
