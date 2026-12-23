package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * A loop from 0 to 1 every [durationMillis], starting at [rest]. While [running] is false no frame is requested at
 * all, so a mark that is off screen costs nothing (docs/design/13-explore-games.md §11). With animations turned off it
 * goes back to [rest], as if the screen had just opened. Read the value while drawing or in `graphicsLayer`, not in
 * composition.
 */
@Composable
internal fun rememberLoop(
    durationMillis: Int,
    running: Boolean,
    rest: Float = 0f,
): FloatState {
    val phase = remember(durationMillis) { mutableFloatStateOf(rest) }
    val enabled = rememberAnimationsEnabled()
    LaunchedEffect(durationMillis, running, enabled) {
        if (!enabled) phase.floatValue = rest
        if (!running || !enabled) return@LaunchedEffect
        val from = phase.floatValue
        var start = -1L
        while (true) {
            withInfiniteAnimationFrameMillis { now ->
                if (start < 0) start = now
                phase.floatValue = (from + (now - start) / durationMillis.toFloat()) % 1f
            }
        }
    }
    return phase
}

/**
 * Tells whether any part of the element is on screen, also inside a scrolling column. It calls back only when that
 * changes, so a scroll frame costs a comparison (review design polish M1).
 */
internal fun Modifier.onVisible(onChange: (Boolean) -> Unit): Modifier =
    composed {
        val last = remember { arrayOfNulls<Boolean>(1) }
        onGloballyPositioned {
            val visible = !it.boundsInWindow().isEmpty
            if (visible != last[0]) {
                last[0] = visible
                onChange(visible)
            }
        }
    }

/**
 * The value at [progress] (0..1) between CSS-style key frames; [easing] applies to each step between two frames, as in
 * CSS. Frames are `at to value`, in order.
 */
internal fun keyframe(
    progress: Float,
    easing: Easing,
    vararg frames: Pair<Float, Float>,
): Float {
    val after = frames.indexOfFirst { it.first >= progress }
    return when {
        after == -1 -> {
            frames.last().second
        }

        after == 0 -> {
            frames.first().second
        }

        else -> {
            val (from, start) = frames[after - 1]
            val (to, end) = frames[after]
            val t = if (to == from) 1f else (progress - from) / (to - from)
            start + (end - start) * easing.transform(t.coerceIn(0f, 1f))
        }
    }
}

internal val Standard: Easing = FloveMotion.standard
internal val Linear: Easing = LinearEasing
