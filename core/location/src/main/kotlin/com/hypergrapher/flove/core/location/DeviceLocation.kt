package com.hypergrapher.flove.core.location

import com.hypergrapher.flove.core.model.location.GeoMath
import com.hypergrapher.flove.core.model.location.GeoPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** How exactly this phone may tell where it is. */
enum class LocationAccess { None, Rough, Precise }

data class LocationPermission(
    val access: LocationAccess = LocationAccess.None,
    /** "Allow all the time", for places and for always sharing. Before Android 10 it follows [access]. */
    val always: Boolean = false,
) {
    /** Places need both: an exact position, also while Flove is closed. */
    val placesWork: Boolean get() = access == LocationAccess.Precise && always
}

/** One reading of the phone. */
data class DeviceFix(
    val point: GeoPoint,
    val accuracyM: Float,
)

/** How often and how exactly to read. */
data class FixRequest(
    val everyMs: Long,
    val exact: Boolean,
    /** For the service: keeps the processor on long enough to send each reading. */
    val background: Boolean = false,
)

/** Lets a reading through every [everyMs], or sooner when I moved [atLeastM]. */
class Pace(
    private val everyMs: Long,
    private val atLeastM: Float,
    private val now: () -> Long,
) {
    private var lastPoint: GeoPoint? = null
    private var lastAt = 0L

    fun due(point: GeoPoint): Boolean {
        val from = lastPoint
        val late = now() - lastAt >= everyMs - SLACK_MS
        if (from != null && !late && GeoMath.metres(from, point) < atLeastM) return false
        lastPoint = point
        lastAt = now()
        return true
    }

    private companion object {
        /** A reading that comes a moment early is this minute's reading. */
        const val SLACK_MS = 2_000L
    }
}

/** This phone's position, permission and battery. */
interface DeviceLocation {
    val permission: StateFlow<LocationPermission>

    /** After a permission dialog, or when a screen comes back from the settings. */
    fun recheck()

    /** Positions until the collector stops; none without the permission. */
    fun fixes(request: FixRequest): Flow<DeviceFix>

    /** Where I am now; null when the phone cannot tell. */
    suspend fun current(): DeviceFix?

    /** 0 to 100, or null when unknown. */
    fun battery(): Int?

    /** The name of a spot from the phone's own geocoder, e.g. "Bergmannstraße 12"; often null (§6). */
    suspend fun nameOf(point: GeoPoint): String?
}
