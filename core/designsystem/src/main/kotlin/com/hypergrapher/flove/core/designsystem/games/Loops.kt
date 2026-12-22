package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * A loop from 0 to 1 every [durationMillis], starting at [rest]. While [running] is false no frame is requested at
 * all, so a mark that is off screen costs nothing (docs/design/13-explore-games.md §11). Read the value while drawing
 * or in `graphicsLayer`, not in composition.
 */
@Composable
internal fun rememberLoop(
    durationMillis: Int,
    running: Boolean,
    rest: Float = 0f,
): FloatState {
    val phase = remember(durationMillis) { mutableFloatStateOf(rest) }
    LaunchedEffect(durationMillis, running) {
        if (!running) return@LaunchedEffect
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

/** Tells whether any part of the element is on screen, also inside a scrolling column. */
internal fun Modifier.onVisible(onChange: (Boolean) -> Unit): Modifier =
    onGloballyPositioned { onChange(!it.boundsInWindow().isEmpty) }
