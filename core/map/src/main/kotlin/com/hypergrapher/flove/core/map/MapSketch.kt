@file:Suppress("MagicNumber") // a drawing: sizes and places on the map

package com.hypergrapher.flove.core.map

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.FloveColors
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.location.GeoMath
import com.hypergrapher.flove.core.model.location.GeoPoint

/**
 * A drawn city in the colours of the map, with the real pins on it (mockup `17-map.html`). It stands in for MapLibre
 * where there is no OpenGL: screenshot tests and the component gallery.
 */
@Composable
fun MapSketch(
    state: FloveMapState,
    content: MapContent,
    insets: MapInsets,
    modifier: Modifier = Modifier,
    status: MapStatus = MapStatus.Ready,
) {
    LaunchedEffect(status) { state.status = status }
    LaunchedEffect(state.move) { state.jump() }
    val c = FloveTheme.colors
    val images = rememberMapImages(content)
    val street = remember { SketchStreets() }
    val points = content.points.ifEmpty { listOf(state.centre) }
    Canvas(modifier) {
        if (status != MapStatus.Failed) street.draw(this, c)
        val view = Fit(points, insets, this)
        content.circles.forEach { circle ->
            val at = view.place(circle.point)
            val r = with(view) { radius(circle) }
            drawCircle(c.sky.copy(alpha = if (circle.on) 0.12f else 0.04f), r, at)
            drawCircle(
                c.sky.copy(alpha = if (circle.on) 0.8f else 0.3f),
                r,
                at,
                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))),
            )
        }
        val me = content.faces.firstOrNull { it.tone == AvatarTone.Me }
        val partner = content.faces.firstOrNull { it.tone == AvatarTone.Partner }
        if (me != null && partner != null) {
            val apart = (view.place(me.point) - view.place(partner.point)).getDistance() / density
            val dots = Trail.dots(me.point, partner.point, apart.toDouble())
            dots.forEachIndexed { i, dot ->
                val color = lerp(c.violet2, c.roseIcon, i / dots.lastIndex.coerceAtLeast(1).toFloat())
                drawCircle(color.copy(alpha = 0.9f), 2.dp.toPx(), view.place(dot))
            }
        }
        content.circles.forEach { circle ->
            val at = view.place(circle.point)
            images[circle.id]?.let {
                drawImage(
                    it,
                    Offset(
                        at.x - it.width / 2,
                        at.y + with(view) { radius(circle) } - 4.dp.toPx(),
                    ),
                )
            }
        }
        (content.photos.map { it.id to it.point } + listOfNotNull(me, partner).map { it.id to it.point })
            .forEach { (id, point) ->
                val image = images[id] ?: return@forEach
                val at = view.place(point)
                drawImage(image, Offset(at.x - image.width / 2, at.y - image.height + GROUND.toPx() / 2))
            }
    }
}

/** The sketch goes where it is sent at once. */
private fun FloveMapState.jump() {
    when (val to = move) {
        is MapMove.To -> {
            centre = to.point
            zoom = to.zoom
        }

        is MapMove.Fit -> {
            val wide = to.points.maxOf { a -> to.points.maxOf { b -> GeoMath.metres(a, b) } }
            centre = GeoPoint(to.points.map { it.lat }.average(), to.points.map { it.lng }.average())
            zoom = if (wide > 0) MapScale.zoomFor(wide, SKETCH_WIDTH_DP, centre.lat) else FloveMapState.NEAR
        }

        null -> {
            return
        }
    }
    move = null
}

private const val SKETCH_WIDTH_DP = 280.0

/** Puts [points] into the part of the sketch that nothing covers. */
private class Fit(
    points: List<GeoPoint>,
    insets: MapInsets,
    scope: DrawScope,
) {
    private val centre = GeoPoint(points.map { it.lat }.average(), points.map { it.lng }.average())
    private val middle: Offset
    val metresPerPx: Double

    init {
        with(scope) {
            val room = PIN.dp.toPx()
            val top = insets.top.dp.toPx() + room * 2
            val free =
                Size(
                    size.width - room * 2,
                    size.height - top - insets.bottom.dp.toPx() - room - NAME_ROOM.dp.toPx(),
                )
            middle = Offset(size.width / 2, top + free.height / 2)
            val x = points.maxOf { metresEast(it) } - points.minOf { metresEast(it) }
            val y = points.maxOf { metresNorth(it) } - points.minOf { metresNorth(it) }
            val fits = maxOf(x / free.width.coerceAtLeast(1f), y / free.height.coerceAtLeast(1f))
            metresPerPx = maxOf(fits, NEAREST / density)
        }
    }

    private fun metresEast(p: GeoPoint) =
        GeoMath.metres(centre, GeoPoint(centre.lat, p.lng)) * if (p.lng < centre.lng) -1 else 1

    private fun metresNorth(p: GeoPoint) =
        GeoMath.metres(centre, GeoPoint(p.lat, centre.lng)) * if (p.lat < centre.lat) -1 else 1

    fun DrawScope.radius(circle: MapCircle) = (circle.radiusM / metresPerPx).toFloat().coerceAtLeast(20.dp.toPx())

    fun place(p: GeoPoint) =
        Offset(
            middle.x + (metresEast(p) / metresPerPx).toFloat(),
            middle.y - (metresNorth(p) / metresPerPx).toFloat(),
        )

    private companion object {
        const val PIN = 44
        const val NAME_ROOM = 32
        const val NEAREST = 3.0
    }
}

/** The streets of the mockup, on its 370 x 824 canvas. */
private class SketchStreets {
    private val water =
        Path().apply {
            moveTo(0f, 470f)
            cubicTo(80f, 430f, 150f, 520f, 230f, 480f)
            cubicTo(290f, 450f, 330f, 430f, 370f, 430f)
            lineTo(370f, 560f)
            cubicTo(300f, 540f, 250f, 590f, 180f, 600f)
            cubicTo(110f, 610f, 60f, 560f, 0f, 590f)
            close()
        }
    private val wide =
        lines("-10 120 380 210", "60 -10 140 470", "250 -10 210 460", "-10 330 380 300", "150 600 130 830")
    private val narrow =
        lines(
            "-10 60 380 90",
            "-10 230 380 250",
            "190 -10 180 460",
            "320 -10 300 450",
            "20 -10 40 460",
            "-10 400 380 380",
            "-10 660 380 640",
            "250 580 280 830",
            "-10 740 380 760",
        )
    private val blocks =
        listOf(
            Offset(74f, 140f) to Size(90f, 70f),
            Offset(205f, 232f) to Size(80f, 55f),
            Offset(40f, 250f) to Size(70f, 60f),
        )

    private fun lines(vararg all: String) =
        all.map { text ->
            val at = text.split(' ').map { it.toFloat() }
            Offset(at[0], at[1]) to Offset(at[2], at[3])
        }

    fun draw(
        scope: DrawScope,
        c: FloveColors,
    ) = with(scope) {
        val s = maxOf(size.width / WIDTH, size.height / HEIGHT)
        scale(s, s, Offset.Zero) {
            blocks.forEach { (at, size) -> drawRect(c.surface, at, size) }
            narrow.forEach { (a, b) -> drawLine(c.card, a, b, 5f, StrokeCap.Round) }
            drawPath(water, c.card)
            wide.forEach { (a, b) -> drawLine(c.card2, a, b, 9f, StrokeCap.Round) }
        }
    }

    private companion object {
        const val WIDTH = 370f
        const val HEIGHT = 824f
    }
}
