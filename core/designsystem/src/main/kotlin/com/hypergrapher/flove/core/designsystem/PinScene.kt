package com.hypergrapher.flove.core.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate

private const val EDGE = 1.7f
private const val LEAN = 30f

/** A pin with its tip at the origin, the head 36 units above it. */
private val pin: Path =
    Path().apply {
        moveTo(0f, 0f)
        cubicTo(-7f, -13f, -18f, -22f, -18f, -37f)
        cubicTo(-18f, -61f, 18f, -61f, 18f, -37f)
        cubicTo(18f, -22f, 7f, -13f, 0f, 0f)
        close()
    }

/** Two pins, one for each of us, that lean together into a heart above a small map. */
internal fun DrawScope.pins(
    ink: SceneInk,
    p: Float,
) = with(ink) {
    val lift = breath(p)
    halo(c.violet, Offset(36f, 46f), 44f)
    halo(c.rose, Offset(64f, 46f), 44f)
    map(this@pins, lift)
    translate(50f, 80f - 3f * lift) {
        rotate(-LEAN - 2f * lift, Offset.Zero) { onePin(listOf(c.violetText, c.violet, c.nightViolet), c.violetText) }
        rotate(LEAN + 2f * lift, Offset.Zero) { onePin(listOf(c.roseIcon, c.rose, c.nightRose), c.blush) }
    }
    // the light the two of them make together
    heart(Offset(50f, 14f - 3f * lift), 9f, c.pinkText, 0.35f + 0.65f * lift)
    sparkle(Offset(90f, 30f), 8f, c.roseIcon, 1f - 0.65f * lift)
    sparkle(Offset(10f, 26f), 7f, c.violet2, 0.35f + 0.65f * breath(p, 0.3f))
}

private fun DrawScope.onePin(
    fill: List<Color>,
    line: Color,
) {
    drawPath(pin, Brush.verticalGradient(fill, -56f, 6f))
    drawPath(pin, line.copy(alpha = 0.75f), style = Stroke(EDGE))
    drawCircle(Color.White.copy(alpha = 0.92f), 7f, Offset(0f, -37f))
    drawCircle(Color.White.copy(alpha = 0.35f), 2.4f, Offset(-9f, -47f))
}

/** A folded map lying under the tips, with a way on it. */
private fun SceneInk.map(
    scope: DrawScope,
    lift: Float,
) = with(scope) {
    val left = quad(14f to 74f, 38f to 70f, 38f to 90f, 8f to 94f)
    val middle = quad(38f to 70f, 62f to 74f, 64f to 94f, 38f to 90f)
    val right = quad(62f to 74f, 86f to 70f, 92f to 90f, 64f to 94f)
    listOf(left to c.nightViolet, middle to c.card2, right to c.nightRose).forEach { (path, color) ->
        drawPath(path, color)
        drawPath(path, c.violet2.copy(alpha = 0.45f), style = Stroke(1.1f))
    }
    val way =
        Path().apply {
            moveTo(18f, 86f)
            cubicTo(30f, 76f, 40f, 90f, 50f, 82f)
            cubicTo(60f, 76f, 70f, 90f, 83f, 79f)
        }
    val dashes = PathEffect.dashPathEffect(floatArrayOf(2.6f, 2.6f), 5.2f * lift)
    drawPath(way, c.sky.copy(alpha = 0.85f), style = Stroke(1.5f, pathEffect = dashes))
}

private fun quad(vararg points: Pair<Float, Float>) =
    Path().apply {
        points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }
        close()
    }
