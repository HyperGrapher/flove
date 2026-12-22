package com.hypergrapher.flove.feature.feed

import com.hypergrapher.flove.core.model.feed.FeedItem
import com.hypergrapher.flove.core.model.feed.FeedTypes

/**
 * Rows for the M13 calendar: a planned or changed event (its title is the quote) and an answer to one. Without a title
 * the row says "an event". The answer of a response is yes, maybe or no (docs/design/05-feed.md).
 */
internal fun eventText(
    context: android.content.Context,
    mine: Boolean,
    name: String,
    quoted: String?,
    item: FeedItem,
): String {
    val type = item.event.type
    val justMe = item.justMe
    val title = quoted ?: context.getString(R.string.feed_event_untitled)
    if (justMe && (type == FeedTypes.EVENT_CREATED || type == FeedTypes.EVENT_UPDATED)) {
        return justMeText(context, type == FeedTypes.EVENT_CREATED, mine, name, title)
    }
    return when (type) {
        FeedTypes.EVENT_CREATED -> {
            when {
                mine && quoted != null -> context.getString(R.string.feed_event_created_mine, title)
                mine -> context.getString(R.string.feed_event_created_mine_untitled)
                quoted != null -> context.getString(R.string.feed_event_created, name, title)
                else -> context.getString(R.string.feed_event_created_untitled, name)
            }
        }

        FeedTypes.EVENT_UPDATED -> {
            when {
                mine && quoted != null -> context.getString(R.string.feed_event_updated_mine, title)
                mine -> context.getString(R.string.feed_event_updated_mine_untitled)
                quoted != null -> context.getString(R.string.feed_event_updated, name, title)
                else -> context.getString(R.string.feed_event_updated_untitled, name)
            }
        }

        else -> {
            answerText(context, mine, name, title, item.answer)
        }
    }
}

/** A "Just me" event reads as its creator's own plan (D-206). */
private fun justMeText(
    context: android.content.Context,
    created: Boolean,
    mine: Boolean,
    name: String,
    title: String,
): String =
    when {
        created && mine -> context.getString(R.string.feed_event_added_own_mine, title)
        created -> context.getString(R.string.feed_event_added_own, name, title)
        mine -> context.getString(R.string.feed_event_updated_own_mine, title)
        else -> context.getString(R.string.feed_event_updated_own, name, title)
    }

/** The row for an answer to an event: who said yes, maybe or no, or the generic "answered" for any other answer. */
private fun answerText(
    context: android.content.Context,
    mine: Boolean,
    name: String,
    title: String,
    answer: String?,
): String {
    val (mineRes, otherRes) =
        when (answer) {
            "yes" -> R.string.feed_event_yes_mine to R.string.feed_event_yes
            "maybe" -> R.string.feed_event_maybe_mine to R.string.feed_event_maybe
            "no" -> R.string.feed_event_no_mine to R.string.feed_event_no
            else -> R.string.feed_event_answered_mine to R.string.feed_event_answered
        }
    return if (mine) context.getString(mineRes, title) else context.getString(otherRes, name, title)
}
