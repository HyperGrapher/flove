package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * A value between [range] in steps of [step], with a tick of the phone at each one (the radius of a place). The knob
 * grows while it is held. [text] is how the value reads.
 */
@Composable
fun StepSlider(
    value: Int,
    onValue: (Int) -> Unit,
    range: IntRange,
    step: Int,
    label: String,
    text: String,
    modifier: Modifier = Modifier,
    color: Color = FloveTheme.colors.sky,
) {
    val c = FloveTheme.colors
    val haptics = LocalHapticFeedback.current
    var width by remember { mutableFloatStateOf(1f) }
    var held by remember { mutableStateOf(false) }
    val animate = rememberAnimationsEnabled()
    val size by animateFloatAsState(if (held) 1f else 0f, if (animate) spring(0.5f, 600f) else snap(), label = "knob")
    val at by animateFloatAsState(
        (value - range.first).toFloat() / (range.last - range.first),
        if (animate) spring(0.8f, 900f) else snap(),
        label = "at",
    )
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onValue)

    fun choose(raw: Float) {
        val next = (range.first + ((raw - range.first) / step).roundToInt() * step).coerceIn(range)
        if (next != current) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            change(next)
        }
    }

    fun touch(x: Float) = choose(range.first + (x / width).coerceIn(0f, 1f) * (range.last - range.first))
    Canvas(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                contentDescription = label
                stateDescription = text
                progressBarRangeInfo =
                    ProgressBarRangeInfo(
                        value.toFloat(),
                        range.first.toFloat()..range.last.toFloat(),
                        (range.last - range.first) / step - 1,
                    )
                setProgress { target ->
                    choose(target)
                    true
                }
            }.onSizeChanged { width = it.width.toFloat() }
            .pointerInput(range, step) { detectTapGestures { touch(it.x) } }
            .pointerInput(range, step) {
                detectHorizontalDragGestures(
                    onDragStart = { held = true },
                    onDragEnd = { held = false },
                    onDragCancel = { held = false },
                ) { event, _ ->
                    event.consume()
                    touch(event.position.x)
                }
            },
    ) {
        val inset = 13.dp.toPx()
        val y = this.size.height / 2
        val end = this.size.width - inset
        val x = inset + (end - inset) * at
        drawLine(c.line2, Offset(inset, y), Offset(end, y), 6.dp.toPx(), StrokeCap.Round)
        drawLine(
            Brush.horizontalGradient(listOf(color.copy(alpha = 0.5f), color), inset, x.coerceAtLeast(inset + 1f)),
            Offset(inset, y),
            Offset(x, y),
            6.dp.toPx(),
            StrokeCap.Round,
        )
        val knob = Offset(x, y)
        val glow = (20 + 8 * size).dp.toPx()
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.45f), Color.Transparent), knob, glow), glow, knob)
        drawCircle(Color.White, (11 + 2 * size).dp.toPx(), knob)
        drawCircle(color, (5 + size).dp.toPx(), knob)
    }
}
