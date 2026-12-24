package com.hypergrapher.flove.feature.feed

import android.content.Context
import com.hypergrapher.flove.core.model.feed.FeedItem
import com.hypergrapher.flove.core.model.feed.FeedTypes
import com.hypergrapher.flove.core.model.feed.NeedsYouRules

/** Rows about sharing locations and about our places (M20). [quoted] is the place's name. */
internal fun locationText(
    context: Context,
    mine: Boolean,
    name: String,
    quoted: String?,
    item: FeedItem,
): String {
    val place = quoted ?: context.getString(R.string.feed_place_gone)
    val on = NeedsYouRules.payloadField(item.event, "on") == "true"
    val both = NeedsYouRules.payloadField(item.event, "both") == "true"
    val (text, args) =
        when (item.event.type) {
            FeedTypes.PLACE_ARRIVE -> {
                (if (mine) R.string.feed_place_arrive_mine else R.string.feed_place_arrive) to place
            }

            FeedTypes.PLACE_LEAVE -> {
                (if (mine) R.string.feed_place_leave_mine else R.string.feed_place_leave) to place
            }

            FeedTypes.TRIP_ARRIVED -> {
                (if (mine) R.string.feed_trip_arrived_mine else R.string.feed_trip_arrived) to null
            }

            else -> {
                consentText(mine, on, both) to null
            }
        }
    return if (mine) context.getString(text, args) else context.getString(text, name, args)
}

private fun consentText(
    mine: Boolean,
    on: Boolean,
    both: Boolean,
): Int =
    when {
        on && both -> if (mine) R.string.feed_location_both_mine else R.string.feed_location_both
        on -> if (mine) R.string.feed_location_asked_mine else R.string.feed_location_asked
        else -> if (mine) R.string.feed_location_off_mine else R.string.feed_location_off
    }
