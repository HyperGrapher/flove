package com.hypergrapher.flove.core.model.location

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * That I stopped something, kept on this phone until the server knows (review M20 H1): it counts here at once, with or
 * without a connection, and no older answer takes it back.
 */
@Serializable
data class LocationWish(
    val kind: Kind,
    /** Only for the couple and the person it was said in. */
    val user: String,
    val couple: String,
) {
    @Serializable
    enum class Kind {
        @SerialName("pause")
        Pause,

        @SerialName("stop_trip")
        StopTrip,

        /** No longer sharing at all. */
        @SerialName("no")
        No,
    }
}

/** What the server said last, with [kind] already true. [LocationState.waiting] says when that changed something. */
fun LocationState.wishing(kind: LocationWish.Kind?): LocationState {
    val home =
        me.copy(mode = me.modeAfter ?: me.mode, modeAfter = null, tripStartedAt = null, tripUntil = null)
    return when (kind) {
        LocationWish.Kind.Pause if me.consented && !me.paused -> {
            quiet(home.copy(paused = true), kind)
        }

        LocationWish.Kind.No if me.consented -> {
            quiet(home.copy(consented = false, paused = false, askedAt = null), kind)
        }

        LocationWish.Kind.StopTrip if me.tripUntil != null -> {
            val position = me.position.takeIf { home.mode != ShareMode.OnMyWay }
            copy(me = home.copy(position = position), waiting = kind)
        }

        else -> {
            this
        }
    }
}

private fun LocationState.quiet(
    me: LocationSide,
    kind: LocationWish.Kind,
) = copy(
    active = false,
    me = me.copy(position = null),
    partner = partner.copy(position = null, atPlace = null),
    waiting = kind,
)
