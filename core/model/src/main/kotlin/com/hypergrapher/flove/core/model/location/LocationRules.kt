package com.hypergrapher.flove.core.model.location

import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Distances on the ground and how they read. */
object GeoMath {
    private const val EARTH_M = 6_371_000.0

    /** Metres between two spots, along the ground. */
    fun metres(
        a: GeoPoint,
        b: GeoPoint,
    ): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val h =
            sin(dLat / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLng / 2).pow(2)
        return 2 * EARTH_M * asin(min(1.0, sqrt(h)))
    }

    /** The circle of [radiusM] around [centre] as a closed ring, for the map. */
    fun ring(
        centre: GeoPoint,
        radiusM: Int,
        points: Int = RING_POINTS,
    ): List<GeoPoint> {
        val dLat = Math.toDegrees(radiusM / EARTH_M)
        val dLng = dLat / cos(Math.toRadians(centre.lat)).coerceAtLeast(MIN_COS)
        return (0..points).map { i ->
            val angle = 2 * Math.PI * (i % points) / points
            GeoPoint(centre.lat + dLat * sin(angle), centre.lng + dLng * cos(angle))
        }
    }

    private const val RING_POINTS = 64
    private const val MIN_COS = 0.01
}

/** "80 m", "2.4 km", "120 km" (German: "2,4 km"). Close by is a number that does not jump with every step. */
object DistanceText {
    private const val KM = 1000.0
    private const val WHOLE_KM_FROM = 10.0
    private const val STEP_M = 10

    fun of(
        metres: Double,
        locale: Locale,
    ): String {
        val rounded = Math.round(metres / STEP_M) * STEP_M
        val km = metres / KM
        return when {
            rounded < KM -> "$rounded m"
            Math.round(km * STEP_M) / STEP_M.toDouble() < WHOLE_KM_FROM -> String.format(locale, "%.1f km", km)
            else -> String.format(locale, "%,d km", Math.round(km))
        }
    }
}

/**
 * Together: within 50 metres, or as far as the two phones may be wrong, up to 150. The server ends a trip by the same
 * rule (`private.location_together`).
 */
object Together {
    const val NEAR_ENOUGH_M = 50.0

    /** An older position does not say where somebody is now (`private.location_fresh` on the server). */
    val FRESH: Duration = Duration.ofMinutes(10)

    /** An older one says nothing about today: no trip ends there. */
    val KNOWN: Duration = Duration.ofHours(24)
    private const val UNSURE_M = 150.0

    fun holds(
        metres: Double,
        myAccuracyM: Float,
        theirAccuracyM: Float,
    ): Boolean = metres <= (myAccuracyM + theirAccuracyM).toDouble().coerceIn(NEAR_ENOUGH_M, UNSURE_M)
}

/** What this phone does for sharing while Flove may be closed. */
enum class BackgroundTask {
    /** On my way: exact, until we are together. */
    Trip,

    /** Always: every minute. */
    Always,

    /** Always, but my partner paused: nothing is read until they go on. */
    Wait,
}

object BackgroundRules {
    /** Null when nothing has to run. [allTheTime]: Android lets Flove read the position while it is closed. */
    fun task(
        state: LocationState?,
        now: Instant,
        allTheTime: Boolean,
    ): BackgroundTask? =
        when {
            state == null -> null
            state.active && state.me.onTrip(now) -> BackgroundTask.Trip
            state.me.modeAt(now) != ShareMode.Always || !allTheTime -> null
            state.active -> BackgroundTask.Always
            state.sharing == SharingState.PausedByPartner -> BackgroundTask.Wait
            else -> null
        }

    /**
     * My own choice leaves nothing to do in the background. Stricter than "[task] is null", which can also mean that
     * this phone has not read everything yet.
     */
    fun over(
        state: LocationState?,
        now: Instant,
    ): Boolean {
        val me = state?.me ?: return false
        return !me.consented || me.paused || (!me.onTrip(now) && me.modeAt(now) != ShareMode.Always)
    }
}

/** The places this phone has to watch, and what changes in the system's list of them. */
object GeofenceRules {
    data class Diff(
        val add: List<WatchedCircle>,
        val remove: List<String>,
    ) {
        val nothing: Boolean get() = add.isEmpty() && remove.isEmpty()
    }

    /** The circles about me, while we both share and nobody paused. */
    fun wanted(state: LocationState?): List<WatchedCircle> =
        state
            ?.takeIf { it.active && it.placesEnabled }
            ?.watch
            .orEmpty()

    /** Clearly not in it: also when the reading is as wrong as the phone says it may be. */
    fun outside(
        place: WatchedCircle,
        at: GeoPoint,
        accuracyM: Float,
    ): Boolean = GeoMath.metres(at, GeoPoint(place.lat, place.lng)) > place.radiusM + accuracyM

    /**
     * What makes a circle a different one for the system. The same circle is never registered again, or the
     * phone would forget that I am inside.
     */
    fun signature(place: WatchedCircle): String = "${place.lat},${place.lng},${place.radiusM}"

    /** [registered] is place id to [signature]. A place that moved is added again, which replaces the old circle. */
    fun diff(
        registered: Map<String, String>,
        wanted: List<WatchedCircle>,
    ): Diff =
        Diff(
            add = wanted.filter { registered[it.id] != signature(it) },
            remove = registered.keys.filter { id -> wanted.none { it.id == id } },
        )
}

/** When the open app tells where I am: it is in front, I share more than trips, and the server says that we both do. */
object LiveRules {
    const val EVERY_MS = 60_000L
    const val AT_LEAST_M = 100f

    fun reports(
        state: LocationState?,
        now: Instant,
    ): Boolean = state != null && state.active && state.me.modeAt(now) != ShareMode.OnMyWay
}
