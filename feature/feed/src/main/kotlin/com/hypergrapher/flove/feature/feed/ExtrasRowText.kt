package com.hypergrapher.flove.feature.feed

import android.content.Context
import com.hypergrapher.flove.core.model.feed.FeedItem
import com.hypergrapher.flove.core.model.feed.FeedTypes
import com.hypergrapher.flove.core.model.feed.NeedsYouRules

/** Rows of Explore's extras (M16). A check-in row never says what was answered. */
internal fun extrasText(
    context: Context,
    mine: Boolean,
    name: String,
    quoted: String?,
    item: FeedItem,
): String {
    val title = quoted.orEmpty()
    return when (item.event.type) {
        FeedTypes.CHECKIN_DONE -> {
            when {
                NeedsYouRules.payloadField(item.event, "both") == "true" -> {
                    context.getString(R.string.feed_checkin_open)
                }

                mine -> {
                    context.getString(R.string.feed_checkin_done_mine)
                }

                else -> {
                    context.getString(R.string.feed_checkin_done, name)
                }
            }
        }

        FeedTypes.DATE_IDEA_MATCH -> {
            context.getString(R.string.feed_date_match, title)
        }

        FeedTypes.BUCKET_ITEM_DONE -> {
            if (mine) {
                context.getString(R.string.feed_bucket_done_mine, title)
            } else {
                context.getString(R.string.feed_bucket_done, name, title)
            }
        }

        else -> {
            if (mine) {
                context.getString(R.string.feed_bucket_added_mine, title)
            } else {
                context.getString(R.string.feed_bucket_added, name, title)
            }
        }
    }
}
