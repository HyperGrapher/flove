package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.model.ActivityType

private const val DECK_UNIT = 120f
private const val ONE_TURN = 7000
private const val FULL_CIRCLE = 360f

/**
 * The record player: the scene of every music card, like the moon of Tonight (docs/design/14-music.md 5.0). The record
 * turns while it is on screen and stands still off screen, with [animate] off and with the system's "remove
 * animations". Decorative.
 */
@Composable
fun Turntable(
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    animate: Boolean = true,
) {
    var visible by remember { mutableStateOf(false) }
    val turn = rememberLoop(ONE_TURN, running = animate && visible && rememberAnimationsEnabled())
    val colors = FloveTheme.colors
    val ink = remember(colors) { TurntableInk(colors) }
    Canvas(modifier.size(size).onVisible { visible = it }) {
        val unit = this.size.minDimension / DECK_UNIT
        scale(unit, unit, pivot = Offset.Zero) { with(ink) { deck(turn.floatValue * FULL_CIRCLE) } }
    }
}

@Suppress("MagicNumber") // a drawing: places on a 120-unit square
private class TurntableInk(
    private val c: FloveColors,
) {
    private val green = ActivityType.Music.color
    private val middle = Offset(56f, 62f)
    private val light =
        Brush.radialGradient(listOf(green.copy(alpha = 0.45f), green.copy(alpha = 0f)), middle, 62f)
    private val label = Brush.linearGradient(listOf(c.rose, c.violet), Offset(39f, 45f), Offset(73f, 79f))
    private val rings = listOf(38f, 33f, 28f, 23f)
    private val heart: Path =
        PathParser()
            .parsePathString("M56 71c-9 -6 -9.5 -13 -4.5 -13 2.5 0 4 1.8 4.5 3 .5 -1.2 2 -3 4.5 -3 5 0 4.5 7 -4.5 13z")
            .toPath()
    private val arm: Path = PathParser().parsePathString("M101 20v26L82 70").toPath()

    fun DrawScope.deck(degrees: Float) {
        drawCircle(light, 62f, middle)
        drawCircle(Color(0xFF14121C), 44f, middle)
        drawCircle(green.copy(alpha = 0.5f), 44f, middle, style = Stroke(1f))
        rings.forEach { drawCircle(Color.White.copy(alpha = 0.12f), it, middle, style = Stroke(1f)) }
        rotate(degrees, middle) {
            drawArc(
                Color.White.copy(alpha = 0.35f),
                startAngle = -90f,
                sweepAngle = 45f,
                useCenter = false,
                topLeft = middle - Offset(38f, 38f),
                size = Size(76f, 76f),
                style = Stroke(3f, cap = StrokeCap.Round),
            )
            drawCircle(label, 17f, middle)
            drawPath(heart, Color.White)
        }
        drawPath(arm, c.text, style = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(c.text2, 7f, Offset(101f, 20f))
        drawLine(green, Offset(86f, 65f), Offset(77f, 76f), 6f, StrokeCap.Round)
    }
}

private const val BAR_LOOP = 1400
private val BAR_SHIFTS = listOf(0f, 0.4f, 0.7f, 0.2f)
private const val BAR_LOW = 0.4f

/** Four bars that move like an equaliser: something is playing. Still like [Turntable]. */
@Composable
fun SoundBars(
    modifier: Modifier = Modifier,
    color: Color = ActivityType.Music.color,
    animate: Boolean = true,
) {
    var visible by remember { mutableStateOf(false) }
    val loop = rememberLoop(BAR_LOOP, running = animate && visible && rememberAnimationsEnabled(), rest = 0.25f)
    Row(
        modifier.height(16.dp).onVisible { visible = it },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        BAR_SHIFTS.forEach { shift ->
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleY = BAR_LOW + (1f - BAR_LOW) * breath(loop.floatValue, shift)
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }.background(color, CircleShape),
            )
        }
    }
}
