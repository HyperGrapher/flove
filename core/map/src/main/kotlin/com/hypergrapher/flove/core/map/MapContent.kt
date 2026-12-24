@file:Suppress("MagicNumber") // a drawing: sizes and places on the map

package com.hypergrapher.flove.core.map

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import com.hypergrapher.flove.core.designsystem.AvatarImage
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.model.location.GeoPoint
import java.time.Instant
import kotlin.math.cos
import kotlin.math.pow

/** One of us on the map. */
@Immutable
data class MapFace(
    val id: String,
    val name: String,
    val tone: AvatarTone,
    val point: GeoPoint,
    val image: AvatarImage? = null,
    /** Above the pin: "2 min ago". */
    val label: String? = null,
    /** Here right now: a mint dot on the pin. */
    val live: Boolean = false,
    /** When this spot was told: a new time sends out a ring. */
    val told: Instant? = null,
)

/** One of our places: a dashed circle with its name. */
@Immutable
data class MapCircle(
    val id: String,
    val name: String,
    val icon: ImageVector,
    val point: GeoPoint,
    val radiusM: Int,
    val on: Boolean = true,
)

/** Memories at one spot: the newest one's photo, and how many there are. */
@Immutable
data class MapPhoto(
    val id: String,
    val name: String,
    val point: GeoPoint,
    val image: AvatarImage? = null,
    val count: Int = 1,
)

@Immutable
data class MapContent(
    val faces: List<MapFace> = emptyList(),
    val circles: List<MapCircle> = emptyList(),
    val photos: List<MapPhoto> = emptyList(),
) {
    /** Everything worth seeing at first: the two of us, or else the photos, or else the places. */
    val points: List<GeoPoint>
        get() =
            faces.map { it.point }.ifEmpty { photos.map { it.point } }.ifEmpty { circles.map { it.point } }
}

/** What covers the map, in dp, so nobody hides under the panel. */
@Immutable
data class MapInsets(
    val top: Int = 0,
    val bottom: Int = 0,
    val sides: Int = 0,
    /** A button in the lower right corner: the credits make room for it. */
    val corner: Int = 0,
)

enum class MapStatus { Loading, Ready, Failed }

internal sealed interface MapMove {
    data class Fit(
        val points: List<GeoPoint>,
        val animate: Boolean,
    ) : MapMove

    data class To(
        val point: GeoPoint,
        val zoom: Double,
        val animate: Boolean,
    ) : MapMove
}

/** Where the map looks. The screens read [centre] and [zoom] and ask for moves; MapLibre itself stays inside. */
@Stable
class FloveMapState(
    centre: GeoPoint = EUROPE,
    zoom: Double = FAR,
) {
    var status by mutableStateOf(MapStatus.Loading)
        internal set
    var centre by mutableStateOf(centre)
        internal set
    var zoom by mutableStateOf(zoom)
        internal set

    /** A finger or an animation is moving the map. */
    var moving by mutableStateOf(false)
        internal set

    /** A finger moved the map, so it stays where the finger left it. */
    var touched by mutableStateOf(false)
        internal set

    /** Where the map was sent, until a finger takes over: exact, also while the map still flies there. */
    var aim by mutableStateOf<GeoPoint?>(null)
        internal set

    /** The spot under the pin of a picker, or the one it is on its way to (review M20 M6). */
    val spot: GeoPoint get() = aim ?: centre

    /** The map is where a finger moved it, not where it was sent. */
    val byFinger: Boolean get() = touched && aim == null

    /** A finger takes the map. */
    internal fun grab() {
        touched = true
        aim = null
    }

    /** The last move asked for; the map takes it as soon as it is there. */
    internal var move by mutableStateOf<MapMove?>(null)

    /** Shows all [points]. */
    fun fit(
        points: List<GeoPoint>,
        animate: Boolean = true,
    ) {
        if (points.isNotEmpty()) move = MapMove.Fit(points, animate)
    }

    fun moveTo(
        point: GeoPoint,
        zoom: Double = NEAR,
        animate: Boolean = true,
    ) {
        aim = point
        move = MapMove.To(point, zoom, animate)
    }

    companion object {
        /** Before anybody has shared anything. */
        val EUROPE = GeoPoint(50.0, 11.0)
        const val FAR = 3.6
        const val NEAR = 15.0
        const val MIN_ZOOM = 3.0
        const val MAX_ZOOM = 17.0
    }
}

/** How big the ground is on the screen (web mercator, 512 dp tiles). */
object MapScale {
    private const val EQUATOR_M = 40_075_016.686
    private const val TILE_DP = 512.0

    fun metresPerDp(
        lat: Double,
        zoom: Double,
    ): Double = cos(Math.toRadians(lat)) * EQUATOR_M / (TILE_DP * 2.0.pow(zoom))

    /** The zoom at which [metres] take [dp] on the screen. */
    fun zoomFor(
        metres: Double,
        dp: Double,
        lat: Double,
    ): Double {
        val perDp = metres / dp
        val zoom = kotlin.math.log2(cos(Math.toRadians(lat)) * EQUATOR_M / (TILE_DP * perDp))
        return zoom.coerceIn(FloveMapState.MIN_ZOOM, FloveMapState.MAX_ZOOM)
    }
}

/** The dotted arc between the two of us, from me to my partner. */
internal object Trail {
    private const val BEND = 0.12
    private const val MIN_DOTS = 5
    private const val MAX_DOTS = 60

    /** Dots every [GAP_DP] on the screen; none when the pins touch. */
    const val GAP_DP = 11.0
    private const val TOO_CLOSE_DP = 70.0

    fun dots(
        from: GeoPoint,
        to: GeoPoint,
        apartDp: Double,
    ): List<GeoPoint> {
        if (apartDp < TOO_CLOSE_DP) return emptyList()
        val n = (apartDp / GAP_DP).toInt().coerceIn(MIN_DOTS, MAX_DOTS)
        val stretch = cos(Math.toRadians((from.lat + to.lat) / 2)).coerceAtLeast(0.1)
        // square to the line, in lengths that look alike on the map
        val midLat = (from.lat + to.lat) / 2 + (to.lng - from.lng) * stretch * BEND
        val midLng = (from.lng + to.lng) / 2 - (to.lat - from.lat) / stretch * BEND
        return (1..n).map { i ->
            val t = i / (n + 1.0)
            val a = (1 - t) * (1 - t)
            val b = 2 * t * (1 - t)
            val c = t * t
            GeoPoint(a * from.lat + b * midLat + c * to.lat, a * from.lng + b * midLng + c * to.lng)
        }
    }
}
