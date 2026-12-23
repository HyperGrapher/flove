@file:Suppress("MagicNumber") // a drawing: sizes and places on the map

package com.hypergrapher.flove.core.map

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled

/**
 * Picks a spot: the pin stands still in the middle and the map moves under it. The pin rises while the map moves and
 * lands when it stops. With [radiusM] its circle is drawn around the spot, in the size it has on the ground.
 */
@Composable
fun MapPicker(
    state: FloveMapState,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    radiusM: Int? = null,
    color: Color = FloveTheme.colors.sky,
    content: MapContent = MapContent(),
) {
    val animate = rememberAnimationsEnabled()
    val lift by animateFloatAsState(
        if (state.moving) 1f else 0f,
        if (animate) spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow) else snap(),
        label = "pinLift",
    )
    val radius by animateFloatAsState(
        (radiusM ?: 0).toFloat(),
        if (animate) spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow) else snap(),
        label = "radius",
    )
    val c = FloveTheme.colors
    val painter = rememberVectorPainter(icon)
    Box(modifier.clipToBounds()) {
        FloveMap(state, Modifier.fillMaxSize(), content)
        Canvas(Modifier.fillMaxSize()) {
            if (radiusM != null) {
                val r = (radius / MapScale.metresPerDp(state.centre.lat, state.zoom)).toFloat().dp.toPx()
                drawCircle(color.copy(alpha = 0.14f), r)
                val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
                drawCircle(color.copy(alpha = 0.85f), r, style = Stroke(1.5.dp.toPx(), pathEffect = dash))
            }
            pin(color, lift)
            val side = 20.dp.toPx()
            translate(center.x - side / 2, center.y - HEAD.toPx() - RISE.toPx() * lift - side / 2) {
                with(painter) { draw(Size(side, side), colorFilter = ColorFilter.tint(c.bg)) }
            }
        }
    }
}

private fun DrawScope.pin(
    color: Color,
    lift: Float,
) {
    // the shadow stays on the ground and gets smaller and softer as the pin rises
    val shadow = (10 - 4 * lift.coerceIn(0f, 1f)).dp.toPx()
    withTransform({
        translate(center.x, center.y)
        scale(1f, 0.36f, Offset.Zero)
    }) {
        drawCircle(
            Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent), Offset.Zero, shadow),
            shadow,
            Offset.Zero,
        )
    }
    drawCircle(color, 2.5.dp.toPx())
    val top = center.y - RISE.toPx() * lift
    val r = 20.dp.toPx()
    val head = Offset(center.x, top - HEAD.toPx())
    val body =
        Path().apply {
            moveTo(center.x, top)
            cubicTo(center.x - r * 0.35f, top - r * 0.75f, head.x - r, head.y + r * 0.75f, head.x - r, head.y)
            cubicTo(head.x - r, head.y - r * 1.33f, head.x + r, head.y - r * 1.33f, head.x + r, head.y)
            cubicTo(head.x + r, head.y + r * 0.75f, center.x + r * 0.35f, top - r * 0.75f, center.x, top)
            close()
        }
    drawPath(body, color)
    drawPath(body, Color.White.copy(alpha = 0.5f), style = Stroke(1.5.dp.toPx()))
    drawCircle(Color.White.copy(alpha = 0.92f), r * 0.72f, head)
}

/** From the tip to the middle of the head. */
private val HEAD = 34.dp
private val RISE = 14.dp
