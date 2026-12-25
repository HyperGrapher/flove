package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max

private const val FULL = 100f

/** The least a bar shows: silence is a dot, not a gap. */
private const val DOT = 0.06f
private const val BAR_SHARE = 0.56f
private const val SPREAD = 0.6f

/** Exactly [count] bars out of [levels], each as high as the loudest moment it stands for. */
internal fun barsOf(
    levels: List<Int>,
    count: Int,
): List<Int> {
    if (levels.isEmpty()) return List(count) { 0 }
    return List(count) { i ->
        val from = i * levels.size / count
        val to = max(from + 1, (i + 1) * levels.size / count)
        levels.subList(from, to.coerceAtMost(levels.size)).max()
    }
}

/**
 * A recording as bars in the love gradient (mockups `hum-title`, `hum-guess`): what has been heard, [progress] 0 to 1,
 * is in colour, the rest is faint. The bars grow from the middle when it appears. Decorative: what it says stands
 * beside it or on its button.
 */
@Composable
fun Waveform(
    peaks: List<Int>,
    modifier: Modifier = Modifier,
    height: Dp = 84.dp,
    bars: Int = 34,
    progress: () -> Float = { 1f },
) {
    val shown = remember(peaks, bars) { barsOf(peaks, bars) }
    val enabled = rememberAnimationsEnabled()
    val grown = remember(peaks) { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(peaks) { grown.animateTo(1f, tween(FloveMotion.SLOW * 2, easing = FloveMotion.standard)) }
    val c = FloveTheme.colors
    Canvas(modifier.fillMaxWidth().height(height)) {
        val done = progress()
        bars(shown.size, c) { i ->
            val place = (i + 0.5f) / shown.size
            // the middle first, the ends last
            val own = ((grown.value * (1 + SPREAD) - SPREAD * abs(place - 0.5f) * 2)).coerceIn(0f, 1f)
            Bar(shown[i] / FULL * own, heard = (done * shown.size - i).coerceIn(0f, 1f))
        }
    }
}

/**
 * The recording while it is made (mockup `hum-record`): [levels] so far, at the place in time they belong to. The
 * newest bar moves with the voice; what is still to come are dots.
 */
@Composable
fun LiveWaveform(
    levels: List<Int>,
    /** 0 to 1 of the longest recording. */
    filled: Float,
    modifier: Modifier = Modifier,
    height: Dp = 84.dp,
    bars: Int = 34,
) {
    val at = (filled * bars).coerceIn(0f, bars.toFloat())
    val whole = at.toInt().coerceAtMost(bars)
    val heard = remember(levels, whole) { if (whole == 0) emptyList() else barsOf(levels, whole) }
    val newest by animateFloatAsState((levels.lastOrNull() ?: 0) / FULL, spring(), label = "voice")
    val c = FloveTheme.colors
    Canvas(modifier.fillMaxWidth().height(height)) {
        bars(bars, c) { i ->
            when {
                i < whole -> Bar(heard[i] / FULL, 1f)
                i == whole && levels.isNotEmpty() -> Bar(newest, 1f)
                else -> Bar(0f, 0f)
            }
        }
    }
}

private class Bar(
    val high: Float,
    /** 0 faint, 1 in colour. */
    val heard: Float,
)

private inline fun DrawScope.bars(
    count: Int,
    c: FloveColors,
    bar: (Int) -> Bar,
) {
    val step = size.width / count
    val wide = step * BAR_SHARE
    val love = Brush.verticalGradient(listOf(c.rose, c.violet2))
    repeat(count) { i ->
        val it = bar(i)
        val high = max(size.height * it.high, max(wide, size.height * DOT))
        val corner = CornerRadius(wide / 2)
        val place = Offset(i * step + (step - wide) / 2, (size.height - high) / 2)
        if (it.heard < 1f) drawRoundRect(c.line2, place, Size(wide, high), corner)
        if (it.heard > 0f) drawRoundRect(love, place, Size(wide, high), corner, alpha = it.heard)
    }
}

private const val BREATH = 3200
private const val VOICE_REACH = 0.34f

/**
 * The big round button of a recording: a microphone that becomes the stop square. While [recording], its rings swell
 * with the voice ([level], 0 to 100) and a line around it shows how much time is used ([filled], 0 to 1).
 */
@Composable
fun RecordButton(
    recording: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    level: Int = 0,
    filled: Float = 0f,
) {
    val c = FloveTheme.colors
    val interaction = remember { MutableInteractionSource() }
    var visible by remember { mutableStateOf(false) }
    val enabled = rememberAnimationsEnabled()
    val idle = rememberLoop(BREATH, running = !recording && visible && enabled, rest = 0.25f)
    val voice by animateFloatAsState(if (recording) level / FULL else 0f, spring(stiffness = 300f), label = "voice")
    val turned by animateFloatAsState(if (recording) 1f else 0f, tween(FloveMotion.MEDIUM), label = "stop")
    Box(
        modifier
            .size(FloveTheme.sizes.recordRings)
            .onVisible { visible = it }
            .drawBehind {
                val button = FloveSizes().recordButton.toPx() / 2
                val swell = if (recording) VOICE_REACH * voice else 0.05f * breath(idle.floatValue)
                drawCircle(c.rose.copy(alpha = 0.07f), button * (1.5f + swell))
                drawCircle(c.rose.copy(alpha = 0.14f), button * (1.23f + swell / 2))
                if (recording) {
                    val r = button * 1.12f
                    drawArc(
                        c.roseText,
                        startAngle = -90f,
                        sweepAngle = 360f * filled.coerceIn(0f, 1f),
                        useCenter = false,
                        topLeft = center - Offset(r, r),
                        size = Size(r * 2, r * 2),
                        style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }.clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .pressScale(interaction)
                .size(FloveTheme.sizes.recordButton)
                .floveGlow(c.rose, CircleShape)
                .clip(CircleShape)
                .background(FloveBrushes.love),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                FloveIcons.Mic,
                null,
                Modifier.size(38.dp).graphicsLayer {
                    alpha = 1f - turned
                    scaleX = 1f - 0.4f * turned
                    scaleY = scaleX
                },
                tint = Color.White,
            )
            Canvas(Modifier.size(28.dp)) {
                val side = size.minDimension * (0.5f + 0.5f * turned)
                drawRoundRect(
                    Color.White,
                    Offset((size.width - side) / 2, (size.height - side) / 2),
                    Size(side, side),
                    CornerRadius(6.dp.toPx()),
                    alpha = turned,
                )
            }
        }
    }
}
