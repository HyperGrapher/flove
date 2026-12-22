package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** A tap on a whole card: it gives a little, and has no ripple. */
@Composable
internal fun Modifier.cardClick(
    onClick: () -> Unit,
    role: Role = Role.Button,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return this
        .pressScale(interaction)
        .clickable(interaction, indication = null, role = role, onClick = onClick)
}

/** Fades and lifts a card in with a small overshoot, 60 ms after the one before it (mockup `cardIn`). */
fun Modifier.cardIn(
    index: Int = 0,
    key: Any? = Unit,
): Modifier =
    composed {
        val animate = rememberAnimationsEnabled()
        val progress =
            remember(key) {
                Animatable(if (animate) 0f else 1f)
            }
        LaunchedEffect(key) {
            progress.animateTo(
                1f,
                tween(FloveMotion.CARD_IN, index * FloveMotion.CARD_STAGGER, FloveMotion.spring),
            )
        }
        graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * 24.dp.toPx()
            val s = 0.96f + 0.04f * p
            scaleX = s
            scaleY = s
        }
    }

/**
 * A number that counts up from zero the first time it is shown (the hero of Home, the counts on Us), then only moves
 * from its last value to the next. It stands at [target] at once with animations off.
 */
@Composable
fun rememberCountUp(target: Int): Int {
    val animate = rememberAnimationsEnabled()
    var started by rememberSaveable { mutableStateOf(!animate) }
    LaunchedEffect(Unit) { started = true }
    val shown by animateFloatAsState(
        targetValue = if (started) target.toFloat() else 0f,
        animationSpec = tween(if (animate) FloveMotion.COUNT else 0, easing = FloveMotion.easeOut),
        label = "count",
    )
    return shown.roundToInt()
}
