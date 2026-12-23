@file:Suppress("MagicNumber") // drawings: places on a 100-unit square

package com.hypergrapher.flove.core.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser

private const val LINE = 1.7f

/** The shapes and gradients of the two map pins, made once and kept by their [SceneInk]. */
internal class PinSceneInk(
    ink: SceneInk,
) {
    private val c = ink.c

    /** A pin with its point at the origin. */
    val pin: Path =
        PathParser()
            .parsePathString("M0 0C-4 -8 -14 -16 -14 -27C-14 -35 -8 -41 0 -41C8 -41 14 -35 14 -27C14 -16 4 -8 0 0Z")
            .toPath()

    /** A heart from one pin's point to the other. */
    val trail: Path =
        PathParser()
            .parsePathString("M30 66C24 54 44 46 50 61C56 46 76 54 70 66C68 76 56 83 50 91C44 83 32 76 30 66Z")
            .toPath()
    val dotted =
        Stroke(2.4f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 6f)))
    val roseHalo = ink.haloBrush(c.rose, Offset(30f, 46f), 34f, 0.30f)
    val violetHalo = ink.haloBrush(c.violet, Offset(70f, 46f), 34f, 0.30f)
    val roseBody = Brush.verticalGradient(listOf(c.roseIcon, c.rose), -41f, 0f)
    val violetBody = Brush.verticalGradient(listOf(c.violet2, c.violet), -41f, 0f)
}

/** Two map pins, rose and violet, leaning together, joined by a dotted heart (the location screens of M20). */
internal fun DrawScope.pins(
    ink: SceneInk,
    p: Float,
) = with(ink) {
    val lift = breath(p)
    halo(pinInk.roseHalo, Offset(30f, 46f), 34f)
    halo(pinInk.violetHalo, Offset(70f, 46f), 34f)
    drawPath(pinInk.trail, c.text.copy(alpha = 0.55f), style = pinInk.dotted)
    pin(ink, Offset(30f, 66f - 2f * lift), 12f + 3f * lift, pinInk.roseBody, c.roseText)
    pin(ink, Offset(70f, 66f - 2f * lift), -12f - 3f * lift, pinInk.violetBody, c.violetText)
    sparkle(Offset(50f, 14f), 9f, c.text, 0.3f + 0.7f * lift)
}

private fun DrawScope.pin(
    ink: SceneInk,
    point: Offset,
    lean: Float,
    body: Brush,
    line: Color,
) = with(ink) {
    translate(point.x, point.y) {
        rotate(lean, Offset.Zero) {
            drawPath(pinInk.pin, body)
            drawPath(pinInk.pin, line, style = Stroke(LINE, join = StrokeJoin.Round))
            drawCircle(c.bg, 6f, Offset(0f, -27f))
            heart(Offset(0f, -27f), 8f, c.text)
        }
    }
}
