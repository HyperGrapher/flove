package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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

/** What the label of the record shows: the heart of the music cards, or the question of "Guess the song" (M21E). */
enum class RecordLabel { Heart, Question }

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
    label: RecordLabel = RecordLabel.Heart,
) {
    var visible by remember { mutableStateOf(false) }
    val turn = rememberLoop(ONE_TURN, running = animate && visible && rememberAnimationsEnabled())
    val colors = FloveTheme.colors
    val ink = remember(colors) { TurntableInk(colors) }
    Canvas(modifier.size(size).onVisible { visible = it }) {
        val unit = this.size.minDimension / DECK_UNIT
        scale(unit, unit, pivot = Offset.Zero) { with(ink) { deck(turn.floatValue * FULL_CIRCLE, label) } }
    }
}

/**
 * The record of a round (mockup `guess-play`): the arm comes down when it starts, the record gathers speed, and a green
 * line runs around it with [progress], 0 to 1 of the clip. Stopped, the arm lifts and the record runs out.
 */
@Composable
fun MysteryRecord(
    playing: Boolean,
    progress: () -> Float,
    modifier: Modifier = Modifier,
    size: Dp = FloveTheme.sizes.recordPlayer,
) {
    val enabled = rememberAnimationsEnabled()
    val colors = FloveTheme.colors
    val ink = remember(colors) { TurntableInk(colors) }
    val on by animateFloatAsState(
        if (playing) 1f else 0f,
        if (enabled) spring(dampingRatio = 0.62f, stiffness = 140f) else snap(),
        label = "arm",
    )
    val turned = remember { mutableFloatStateOf(TILT) }
    val current by rememberUpdatedState(playing)
    LaunchedEffect(playing, enabled) {
        if (!enabled) return@LaunchedEffect
        var speed = if (current) 0f else 1f
        var last = -1L
        while (current || speed > 0f) {
            withInfiniteAnimationFrameMillis { now ->
                val step = if (last < 0) 0L else now - last
                last = now
                speed = (speed + step / RUN_UP * if (current) 1f else -1f).coerceIn(0f, 1f)
                turned.floatValue = (turned.floatValue + speed * step * FULL_CIRCLE / CLIP_TURN) % FULL_CIRCLE
            }
        }
    }
    Canvas(modifier.size(size)) {
        val unit = this.size.minDimension / DECK_UNIT
        scale(unit, unit, pivot = Offset.Zero) {
            with(ink) { deck(turned.floatValue, RecordLabel.Question, on.coerceAtLeast(0f), progress()) }
        }
    }
}

private const val TILT = 14f
private const val CLIP_TURN = 2600f
private const val RUN_UP = 700f

private const val ARM_AWAY = -24f

@Suppress("MagicNumber") // a drawing: places on a 120-unit square
internal class TurntableInk(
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
    private val mark: Path =
        PathParser()
            .parsePathString("M50.6 57.6a5.5 5.5 0 1 1 8.3 4.8c-1.9 1.1 -2.9 2 -2.9 3.4")
            .toPath()
    private val arm: Path = PathParser().parsePathString("M101 20v26L82 70").toPath()

    /** [on]: 0 the arm is off the record, 1 it plays. [heard]: the green line around the record; null without one. */
    fun DrawScope.deck(
        degrees: Float,
        label: RecordLabel = RecordLabel.Heart,
        on: Float = 1f,
        heard: Float? = null,
    ) {
        drawCircle(light, 62f, middle, alpha = 0.55f + 0.45f * on.coerceAtMost(1f))
        if (heard != null) heardLine(heard)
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
            drawCircle(this@TurntableInk.label, 17f, middle)
            if (label == RecordLabel.Heart) drawPath(heart, Color.White) else question()
        }
        rotate(ARM_AWAY * (1f - on), Offset(101f, 20f)) {
            drawPath(arm, c.text, style = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawLine(green, Offset(86f, 65f), Offset(77f, 76f), 6f, StrokeCap.Round)
        }
        drawCircle(c.text2, 7f, Offset(101f, 20f))
    }

    private fun DrawScope.question() {
        drawPath(mark, Color.White, style = Stroke(3.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(Color.White, 2.1f, Offset(56f, 70.6f))
    }

    private fun DrawScope.heardLine(heard: Float) {
        val r = 49.5f
        val line = Stroke(2.4f, cap = StrokeCap.Round)
        drawCircle(Color.White.copy(alpha = 0.1f), r, middle, style = Stroke(2.4f))
        if (heard > 0f) {
            drawArc(
                green,
                startAngle = -90f,
                sweepAngle = FULL_CIRCLE * heard.coerceAtMost(1f),
                useCenter = false,
                topLeft = middle - Offset(r, r),
                size = Size(r * 2, r * 2),
                style = line,
            )
        }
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
