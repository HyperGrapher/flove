@file:Suppress("MagicNumber") // a drawing: sizes and places on the map

package com.hypergrapher.flove.core.map

import android.content.Context
import android.graphics.Color.TRANSPARENT
import android.net.ConnectivityManager
import android.view.Gravity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.getSystemService
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.FloveColors
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.model.location.GeoMath
import com.hypergrapher.flove.core.model.location.GeoPoint
import kotlinx.coroutines.flow.filterNotNull
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.VectorSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

/** MapLibre in Compose. Made when the map opens, destroyed when it leaves, so its memory goes back (§7). */
@Composable
internal fun MapLibreSurface(
    state: FloveMapState,
    content: MapContent,
    insets: MapInsets,
    onTap: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = FloveTheme.colors
    val description = stringResource(R.string.map_description)
    val tap by rememberUpdatedState(onTap)
    var drawing by remember { mutableStateOf<MapDrawing?>(null) }
    val view = remember { newMapView(context, state, colors) }

    FollowLifecycle(view)
    DisposableEffect(view) {
        val map = MapHolder(view, state, colors, density) { tap(it) }
        map.open(context) { drawing = it }
        onDispose { drawing = null }
    }
    GiveUpLoading(state)

    val images = rememberMapImages(content)
    val current = drawing
    if (current != null) {
        LaunchedEffect(current, insets) { current.inset(insets) }
        LaunchedEffect(
            current,
            content,
            images.toMap(),
            state.zoom.toStep(),
        ) { current.draw(content, images, state.zoom) }
        val animate by rememberUpdatedState(rememberAnimationsEnabled())
        LaunchedEffect(current) {
            snapshotFlow { state.move }.filterNotNull().collect {
                current.go(it, animate)
                state.move = null
            }
        }
        Ripples(current, content.faces, animate)
    }
    AndroidView({ view }, modifier.semantics { contentDescription = description })
}

/** The dots of the trail are laid again only when the zoom changed enough to see it. */
private fun Double.toStep(): Int = (this * 2).toInt()

/** A ring goes out from a face that just told where it is. */
@Composable
private fun Ripples(
    drawing: MapDrawing,
    faces: List<MapFace>,
    animate: Boolean,
) {
    val partner = faces.firstOrNull { it.tone == AvatarTone.Partner } ?: return
    val ring = remember(drawing) { Animatable(0f) }
    LaunchedEffect(drawing, partner.told, animate) {
        if (!animate) {
            // a ring on its way is gone at once
            drawing.ripple(1f)
            return@LaunchedEffect
        }
        ring.snapTo(0f)
        repeat(RIPPLES) {
            ring.snapTo(0f)
            ring.animateTo(1f, tween(FloveMotion.PULSE, easing = FloveMotion.easeOut)) { drawing.ripple(value) }
        }
    }
}

private const val RIPPLES = 2

private fun newMapView(
    context: Context,
    state: FloveMapState,
    colors: FloveColors,
): MapView {
    // Once, the first time a map is shown: loading it takes a moment on old phones.
    MapLibre.getInstance(context.applicationContext)
    val options =
        MapLibreMapOptions
            .createFromAttributes(context)
            .camera(
                CameraPosition
                    .Builder()
                    .target(state.centre.latLng())
                    .zoom(state.zoom)
                    .build(),
            ).foregroundLoadColor(colors.bg.toArgb())
            .minZoomPreference(FloveMapState.MIN_ZOOM)
            .maxZoomPreference(FloveMapState.MAX_ZOOM)
            .logoEnabled(false)
            .compassEnabled(false)
            .rotateGesturesEnabled(false)
            .tiltGesturesEnabled(false)
            .attributionEnabled(true)
            .attributionGravity(Gravity.BOTTOM or Gravity.START)
            .attributionTintColor(colors.text2.toArgb())
    return MapView(context, options).apply {
        setBackgroundColor(TRANSPARENT)
        onCreate(null)
    }
}

/** `MapView` wants every step of the lifecycle told by hand. */
@Composable
private fun FollowLifecycle(view: MapView) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(view, lifecycle) {
        var started = false
        var resumed = false
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> if (!started) view.onStart().also { started = true }
                    Lifecycle.Event.ON_RESUME -> if (!resumed) view.onResume().also { resumed = true }
                    Lifecycle.Event.ON_PAUSE -> if (resumed) view.onPause().also { resumed = false }
                    Lifecycle.Event.ON_STOP -> if (started) view.onStop().also { started = false }
                    else -> Unit
                }
            }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (resumed) view.onPause()
            if (started) view.onStop()
            view.onDestroy()
        }
    }
}

/** Connects the view with the [state]: loading, failing, moving, tapping. */
private class MapHolder(
    private val view: MapView,
    private val state: FloveMapState,
    private val colors: FloveColors,
    private val density: Density,
    private val onTap: (String) -> Unit,
) {
    fun open(
        context: Context,
        onReady: (MapDrawing) -> Unit,
    ) {
        val style =
            context.resources
                .openRawResource(R.raw.map_style_dark)
                .bufferedReader()
                .use { it.readText() }
        view.addOnDidFailLoadingMapListener { if (state.status != MapStatus.Ready) state.status = MapStatus.Failed }
        view.getMapAsync { map ->
            view.addOnDidFinishRenderingMapListener { full ->
                if (full && state.status != MapStatus.Ready) {
                    state.status = if (hasGround(context, map)) MapStatus.Ready else MapStatus.Failed
                }
            }
            map.addOnCameraMoveStartedListener { reason ->
                state.moving = true
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) state.grab()
            }
            map.addOnCameraMoveListener { read(map) }
            map.addOnCameraIdleListener {
                read(map)
                state.moving = false
            }
            map.setStyle(Style.Builder().fromJson(style)) { loaded ->
                val drawing = MapDrawing(map, loaded, colors, density)
                drawing.prepare()
                map.addOnMapClickListener { at ->
                    val hit = drawing.hit(at)
                    if (hit != null) onTap(hit)
                    hit != null
                }
                onReady(drawing)
            }
        }
    }

    private fun read(map: MapLibreMap) {
        val camera = map.cameraPosition
        camera.target?.let { state.centre = GeoPoint(it.latitude, it.longitude) }
        state.zoom = camera.zoom
    }

    /**
     * Whether there is a map under the pins. A tile that failed counts as finished for MapLibre, so an offline map
     * would be "ready" and empty.
     */
    @Suppress("SpreadOperator") // MapLibre takes the layers as varargs
    private fun hasGround(
        context: Context,
        map: MapLibreMap,
    ): Boolean {
        val all = android.graphics.RectF(0f, 0f, view.width.toFloat(), view.height.toFloat())
        if (map.queryRenderedFeatures(all, *GROUND_LAYERS).isNotEmpty()) return true
        // the open sea or a wood has nothing to draw either
        val online = context.getSystemService<ConnectivityManager>()?.activeNetwork != null
        val source = map.style?.getSourceAs<VectorSource>("openmaptiles")
        return online && !source?.attribution.isNullOrEmpty()
    }

    private companion object {
        val GROUND_LAYERS =
            arrayOf(
                "water",
                "landuse_park",
                "highway_minor",
                "highway_major_inner",
                "highway_motorway_inner",
                "place_town",
            )
    }
}

/** What each source of the map shows: while a face glides, our places need not be drawn sixty times a second (L9). */
internal class DrawnOnce {
    private val last = mutableMapOf<String, Any?>()

    fun isNew(
        source: String,
        data: Any?,
    ): Boolean {
        if (source in last && last[source] == data) return false
        last[source] = data
        return true
    }
}

/** Our own layers on the style, changed only through their data. */
internal class MapDrawing(
    private val map: MapLibreMap,
    private val style: Style,
    private val colors: FloveColors,
    private val density: Density,
) {
    private val painted = mutableMapOf<String, Any>()
    private val drawn = DrawnOnce()
    private var insets = MapInsets()
    private var partner: GeoPoint? = null

    fun prepare() {
        SOURCES.forEach { style.addSource(GeoJsonSource(it)) }
        val on = Expression.get("on")
        style.addLayer(
            FillLayer("flove-circles", CIRCLES).withProperties(
                PropertyFactory.fillColor(colors.sky.toArgb()),
                PropertyFactory.fillOpacity(
                    Expression.switchCase(on, Expression.literal(0.12f), Expression.literal(0.04f)),
                ),
            ),
        )
        style.addLayer(
            LineLayer("flove-circles-edge", CIRCLES).withProperties(
                PropertyFactory.lineColor(colors.sky.toArgb()),
                PropertyFactory.lineOpacity(
                    Expression.switchCase(on, Expression.literal(0.8f), Expression.literal(0.3f)),
                ),
                PropertyFactory.lineWidth(1.5f),
                PropertyFactory.lineDasharray(arrayOf(3f, 2.5f)),
            ),
        )
        style.addLayer(
            CircleLayer("flove-trail", TRAIL).withProperties(
                PropertyFactory.circleRadius(2f),
                PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
                PropertyFactory.circleOpacity(0.9f),
            ),
        )
        style.addLayer(
            CircleLayer("flove-ripple", RIPPLE).withProperties(
                PropertyFactory.circleColor(TRANSPARENT),
                PropertyFactory.circleStrokeColor(colors.roseIcon.toArgb()),
                PropertyFactory.circleStrokeWidth(2f),
                PropertyFactory.circleStrokeOpacity(0f),
            ),
        )
        symbols("flove-circle-names", NAMES, lift = -4f, anchor = Property.ICON_ANCHOR_TOP)
        symbols("flove-photos", PHOTOS, lift = GROUND.value / 2)
        symbols("flove-faces", FACES, lift = GROUND.value / 2)
    }

    private fun symbols(
        id: String,
        source: String,
        lift: Float,
        anchor: String = Property.ICON_ANCHOR_BOTTOM,
    ) {
        style.addLayer(
            SymbolLayer(id, source).withProperties(
                PropertyFactory.iconImage(Expression.get("image")),
                PropertyFactory.iconAnchor(anchor),
                PropertyFactory.iconOffset(arrayOf(0f, lift)),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
            ),
        )
    }

    fun inset(next: MapInsets) {
        insets = next
        val start = with(density) { 10.dp.roundToPx() }
        val bottom = with(density) { next.bottom.dp.roundToPx() } + with(density) { 4.dp.roundToPx() }
        map.uiSettings.setAttributionMargins(start, 0, 0, bottom)
    }

    fun draw(
        content: MapContent,
        images: Map<String, androidx.compose.ui.graphics.ImageBitmap>,
        zoom: Double,
    ) {
        if (!style.isFullyLoaded && map.style !== style) return
        images.forEach { (id, bitmap) ->
            if (painted[id] !== bitmap) {
                style.addImage(id, bitmap.asAndroidBitmap())
                painted[id] = bitmap
            }
        }
        set(CIRCLES, content.circles) { content.circles.map { it.ring() } }
        // the name hangs on the lower edge of its circle, where no pin stands
        val names = content.circles.filter { it.id in images }
        set(NAMES, names) { names.map { pin(it.id, it.foot()) } }
        val photos = content.photos.filter { it.id in images }.map { it.id to it.point }
        set(PHOTOS, photos) { photos.map { (id, point) -> pin(id, point) } }
        // my partner is drawn last, on top of me
        val faces = content.faces.sortedBy { it.tone == AvatarTone.Partner }
        val pins = faces.filter { it.id in images }.map { it.id to it.point }
        set(FACES, pins) { pins.map { (id, point) -> pin(id, point) } }
        partner = faces.firstOrNull { it.tone == AvatarTone.Partner }?.point
        set(RIPPLE, partner) { listOfNotNull(partner?.let { Feature.fromGeometry(it.point()) }) }
        set(TRAIL, faces.map { it.id to it.point } to zoom) { trail(faces, zoom) }
    }

    private fun trail(
        faces: List<MapFace>,
        zoom: Double,
    ): List<Feature> {
        val me = faces.firstOrNull { it.tone == AvatarTone.Me } ?: return emptyList()
        val other = faces.firstOrNull { it.tone == AvatarTone.Partner } ?: return emptyList()
        val apart = GeoMath.metres(me.point, other.point) / MapScale.metresPerDp(me.point.lat, zoom)
        val dots = Trail.dots(me.point, other.point, apart)
        return dots.mapIndexed { i, dot ->
            val color = lerp(colors.violet2, colors.roseIcon, i / dots.lastIndex.coerceAtLeast(1).toFloat())
            Feature.fromGeometry(dot.point()).apply { addStringProperty("color", color.hex()) }
        }
    }

    fun ripple(at: Float) {
        if (map.style !== style) return
        style.getLayerAs<CircleLayer>("flove-ripple")?.setProperties(
            PropertyFactory.circleRadius(8f + 40f * at),
            PropertyFactory.circleStrokeOpacity(if (partner == null) 0f else 0.7f * (1f - at)),
        )
    }

    fun go(
        move: MapMove,
        allowed: Boolean,
    ) {
        val update =
            when (move) {
                is MapMove.To -> {
                    CameraUpdateFactory.newCameraPosition(camera(move.point.latLng(), move.zoom))
                }

                is MapMove.Fit -> {
                    fit(move.points)
                }
            } ?: return
        val animated = if (move is MapMove.To) move.animate else (move as MapMove.Fit).animate
        if (animated && allowed) map.animateCamera(update, FLY_MS) else map.moveCamera(update)
    }

    private fun fit(points: List<GeoPoint>): org.maplibre.android.camera.CameraUpdate? {
        val spread = points.any { GeoMath.metres(it, points.first()) > ONE_SPOT_M }
        if (!spread) return CameraUpdateFactory.newCameraPosition(camera(points.first().latLng(), FloveMapState.NEAR))
        val bounds = LatLngBounds.Builder().includes(points.map { it.latLng() }).build()
        val padding = insets.pixels(extra = PIN_ROOM)
        val found = map.getCameraForLatLngBounds(bounds, padding) ?: return null
        return CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder(found).zoom(found.zoom.coerceAtMost(FloveMapState.NEAR + 1)).build(),
        )
    }

    private fun camera(
        target: LatLng,
        zoom: Double,
    ) = CameraPosition
        .Builder()
        .target(target)
        .zoom(zoom)
        .padding(insets.pixels(extra = 0).map { it.toDouble() }.toDoubleArray())
        .build()

    /** Left, top, right, bottom. A pin stands above its spot and a name hangs below, so both get more room. */
    private fun MapInsets.pixels(extra: Int): IntArray =
        with(density) {
            intArrayOf(
                (sides + extra).dp.roundToPx(),
                (top + extra * 2).dp.roundToPx(),
                (sides + extra).dp.roundToPx(),
                (bottom + extra + if (extra > 0) NAME_ROOM else 0).dp.roundToPx(),
            )
        }

    fun hit(at: LatLng): String? {
        val point = map.projection.toScreenLocation(at)
        return map
            .queryRenderedFeatures(point, "flove-faces", "flove-photos", "flove-circle-names")
            .firstOrNull()
            ?.getStringProperty("image")
    }

    private fun set(
        source: String,
        /** What the features are made of; the same again draws nothing. */
        data: Any?,
        features: () -> List<Feature>,
    ) {
        if (!drawn.isNew(source, data)) return
        style.getSourceAs<GeoJsonSource>(source)?.setGeoJson(FeatureCollection.fromFeatures(features()))
    }

    private fun pin(
        id: String,
        point: GeoPoint,
    ) = Feature.fromGeometry(point.point()).apply { addStringProperty("image", id) }

    private fun MapCircle.ring() =
        Feature
            .fromGeometry(Polygon.fromLngLats(listOf(GeoMath.ring(point, radiusM).map { it.point() })))
            .apply { addBooleanProperty("on", on) }

    private fun MapCircle.foot() = GeoMath.ring(point, radiusM).minBy { it.lat }

    private companion object {
        const val CIRCLES = "flove-circles"
        const val NAMES = "flove-names"
        const val TRAIL = "flove-trail"
        const val RIPPLE = "flove-ripple"
        const val PHOTOS = "flove-photos"
        const val FACES = "flove-faces"
        val SOURCES = listOf(CIRCLES, NAMES, TRAIL, RIPPLE, PHOTOS, FACES)
        const val FLY_MS = 900
        const val ONE_SPOT_M = 30.0

        /** dp around the outermost pins. */
        const val PIN_ROOM = 44
        const val NAME_ROOM = 32
    }
}

private fun GeoPoint.latLng() = LatLng(lat, lng)

private fun GeoPoint.point(): Point = Point.fromLngLat(lng, lat)

private fun Color.hex(): String = String.format(java.util.Locale.ROOT, "#%06X", toArgb() and 0xFFFFFF)
