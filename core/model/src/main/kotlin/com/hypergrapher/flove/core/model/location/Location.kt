package com.hypergrapher.flove.core.model.location

import com.hypergrapher.flove.core.model.games.GameTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.time.Instant

/*
 * Location and places (M20, docs/design/06-location.md). The shapes come from `location_state()` and stay as JSON in
 * Room, so the screen opens at once.
 */

/** A spot on the earth. */
@Serializable
data class GeoPoint(
    val lat: Double,
    val lng: Double,
)

/** How one of us shares; everybody decides for themself (docs/design/06-location.md §3). */
@Serializable
enum class ShareMode {
    /** Every minute, also while Flove is closed. */
    @SerialName("always")
    Always,

    /** While Flove is open; closed, the last spot stays. */
    @SerialName("live")
    Live,

    /** Only on a trip, until we are together. */
    @SerialName("on_my_way")
    OnMyWay,
    ;

    val id: String get() =
        when (this) {
            Always -> "always"
            Live -> "live"
            OnMyWay -> "on_my_way"
        }
}

/** The latest position of one of us; there is no history. */
@Serializable
data class SharedPosition(
    val lat: Double,
    val lng: Double,
    /** With decimals: a phone says "14.7 metres". */
    @SerialName("accuracy_m") val accuracyM: Float? = null,
    val battery: Int? = null,
    @SerialName("updated_at") val updatedAt: GameTime = Instant.EPOCH,
) {
    val point: GeoPoint get() = GeoPoint(lat, lng)

    /** The phone only knew roughly where it was ("Approximate" in the permission dialog). */
    val rough: Boolean get() = (accuracyM ?: 0f) >= ROUGH_M

    private companion object {
        const val ROUGH_M = 1000f
    }
}

/** The place somebody arrived at last and has not left. */
@Serializable
data class AtPlace(
    val id: String,
    val since: GameTime,
)

/** What one of us decided about sharing, and where they are when both of us said yes. */
@Serializable
data class LocationSide(
    val consented: Boolean = false,
    val mode: ShareMode = ShareMode.Live,
    /** What a running trip goes back to; null when only trips are shared. */
    @SerialName("mode_after") val modeAfter: ShareMode? = null,
    val paused: Boolean = false,
    @SerialName("asked_at") val askedAt: GameTime? = null,
    @SerialName("trip_started_at") val tripStartedAt: GameTime? = null,
    @SerialName("trip_until") val tripUntil: GameTime? = null,
    val position: SharedPosition? = null,
    @SerialName("at_place") val atPlace: AtPlace? = null,
) {
    fun onTrip(now: Instant): Boolean = tripUntil?.isAfter(now) == true

    /** The mode that counts at [now]: a trip whose time is up has gone back to the one before. */
    fun modeAt(now: Instant): ShareMode = if (onTrip(now)) mode else modeAfter ?: mode
}

/** The picture of a place; it is stored by its name, so an unknown one falls back to the pin. */
enum class PlaceIcon(
    val id: String,
) {
    Home("home"),
    Work("work"),
    Study("study"),
    Gym("gym"),
    Food("food"),
    Heart("heart"),
    Pin("pin"),
    ;

    companion object {
        fun of(id: String?): PlaceIcon = entries.firstOrNull { it.id == id } ?: Pin
    }
}

/** A circle of mine that tells me when my partner arrives and leaves. Only I see it. */
@Serializable
data class Place(
    val id: String,
    val name: String,
    val icon: String = "pin",
    val lat: Double,
    val lng: Double,
    @SerialName("radius_m") val radiusM: Int = DEFAULT_RADIUS_M,
    val active: Boolean = true,
) {
    val point: GeoPoint get() = GeoPoint(lat, lng)
    val picture: PlaceIcon get() = PlaceIcon.of(icon)

    companion object {
        const val MAX = 5
        const val NAME_MAX = 40
        const val MIN_RADIUS_M = 100
        const val MAX_RADIUS_M = 1000
        const val RADIUS_STEP_M = 50
        const val DEFAULT_RADIUS_M = 200
    }
}

/** A circle my partner made about me: enough for this phone to notice it, and nothing to show. */
@Serializable
data class WatchedCircle(
    val id: String,
    val lat: Double,
    val lng: Double,
    @SerialName("radius_m") val radiusM: Int = Place.DEFAULT_RADIUS_M,
)

/** Everything the location screens show. [active] is the server's word: both said yes, nobody paused, premium. */
@Serializable
data class LocationState(
    val active: Boolean = false,
    @SerialName("places_enabled") val placesEnabled: Boolean = true,
    /** My partner asked, and I have not answered since. */
    val asked: Boolean = false,
    val me: LocationSide = LocationSide(),
    val partner: LocationSide = LocationSide(),
    /** Mine; my partner's stay theirs. */
    val places: List<Place> = emptyList(),
    /** What this phone looks out for, for my partner. */
    val watch: List<WatchedCircle> = emptyList(),
    /** Already true on this phone, and the server does not know yet. */
    @Transient val waiting: LocationWish.Kind? = null,
) {
    val sharing: SharingState get() = SharingState.of(me, partner)
}

/** Where we both stand; the consent screen, the Us tile and the pill on the map all read this. */
enum class SharingState {
    /** Neither of us said yes. */
    Off,

    /** I said yes and wait. */
    OnlyMe,

    /** My partner said yes and waits. */
    OnlyPartner,

    /** We both share. */
    Both,

    /** We both said yes, and I (or both of us) paused. */
    PausedByMe,

    PausedByPartner,
    ;

    /** The lock is open. A pause does not take the yes back. */
    val bothSaidYes: Boolean get() = this == Both || this == PausedByMe || this == PausedByPartner

    companion object {
        fun of(
            me: LocationSide,
            partner: LocationSide,
        ): SharingState =
            when {
                !me.consented && !partner.consented -> Off
                !partner.consented -> OnlyMe
                !me.consented -> OnlyPartner
                me.paused -> PausedByMe
                partner.paused -> PausedByPartner
                else -> Both
            }
    }
}
