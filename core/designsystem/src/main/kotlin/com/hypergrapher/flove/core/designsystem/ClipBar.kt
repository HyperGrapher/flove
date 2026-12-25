package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.model.ActivityType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private const val BARS = 62
private const val BAR_WIDE = 0.5f
private const val REST = 0.42f

/**
 * A whole song as a drawing, and a window over the seconds that are chosen (mockup `guess-clip`). A finger moves the
 * window; what was played of it ([heard], 0 to 1) fills with light. The bars are a drawing, not the song's real sound:
 * Spotify doesn't give that away. [label] says what the bar is for, [spoken] where the window starts.
 */
@Composable
fun ClipBar(
    /** Where the window starts and how wide it is, both as a part of the song. */
    start: Float,
    window: Float,
    onMove: (Float) -> Unit,
    label: String,
    spoken: String,
    modifier: Modifier = Modifier,
    heard: () -> Float = { 0f },
) {
    val c = FloveTheme.colors
    val green = ActivityType.Music.color
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    val move by rememberUpdatedState(onMove)
    val wide by rememberUpdatedState(window)
    var held by remember { mutableStateOf(false) }
    val glow by animateFloatAsState(if (held) 1f else 0f, tween(FloveMotion.FAST), label = "clip")
    val shownWindow by animateFloatAsState(window, tween(FloveMotion.MEDIUM), label = "window")
    Canvas(
        modifier
            .fillMaxWidth()
            .height(FloveTheme.sizes.clipBar)
            .background(c.fillFaint, shape)
            .border(1.dp, c.line, shape)
            .semantics {
                contentDescription = label
                stateDescription = spoken
                progressBarRangeInfo = ProgressBarRangeInfo(start, 0f..(1f - window).coerceAtLeast(0f))
                setProgress { target ->
                    onMove(target)
                    true
                }
            }.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val inner = size.width - 2 * Inset.toPx()

                    fun put(x: Float) = move((x - Inset.toPx()) / inner - wide / 2)
                    held = true
                    put(down.position.x)
                    horizontalDrag(down.id) { change ->
                        put(change.position.x)
                        change.consume()
                    }
                    held = false
                }
            }.padding(horizontal = Inset),
    ) {
        val least = MinWindow.toPx() / size.width
        val part = shownWindow.coerceIn(least, 1f)
        // a short clip of a long song still has a window one can see; it stays inside the bar
        val from = (start + (shownWindow - part) / 2).coerceIn(0f, 1f - part) * size.width
        val to = from + part * size.width
        song(c, REST)
        val inside = Path()
        inside.addRoundRect(RoundRect(from, 0f, to, size.height, CornerRadius(12.dp.toPx())))
        clipPath(inside) {
            drawRect(green.copy(alpha = 0.16f + 0.1f * glow))
            song(c, 1f)
            val gone = from + (to - from) * heard()
            clipRect(from, 0f, gone, size.height) { drawRect(green.copy(alpha = 0.34f)) }
        }
        val edge = 2.dp.toPx() + glow.dp.toPx()
        val top = -edge / 2
        drawRoundRect(
            green.copy(alpha = 0.25f * glow),
            Offset(from - 6.dp.toPx(), top - 2.dp.toPx()),
            Size(to - from + 12.dp.toPx(), size.height + 4.dp.toPx()),
            CornerRadius(16.dp.toPx()),
        )
        drawRoundRect(
            green,
            Offset(from, 0f),
            Size(to - from, size.height),
            CornerRadius(12.dp.toPx()),
            style = Stroke(edge),
        )
    }
}

private val Inset = 12.dp
private val MinWindow = 26.dp

private fun DrawScope.song(
    c: FloveColors,
    alpha: Float,
) {
    val step = size.width / BARS
    val high = size.height
    val love = Brush.verticalGradient(listOf(c.rose, c.violet2), high * 0.2f, high * 0.8f)
    repeat(BARS) { i ->
        val level = BarLevels[i] * high
        drawRoundRect(
            love,
            Offset(i * step + step * (1 - BAR_WIDE) / 2, (high - level) / 2),
            Size(step * BAR_WIDE, level),
            CornerRadius(step),
            alpha = alpha,
        )
    }
}

/** Verses and choruses: two waves over each other, the same for every song. */
@Suppress("MagicNumber")
private val BarLevels =
    List(BARS) { i ->
        val slow = abs(sin(i * PI / 11)).toFloat()
        val fast = abs(sin(i * 1.9)).toFloat()
        0.1f + 0.24f * slow + 0.3f * fast * slow
    }
