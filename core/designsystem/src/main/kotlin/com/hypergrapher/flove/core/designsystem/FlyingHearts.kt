package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.sin

/** Hearts in the air. [send] lets a few more go; they are gone after some seconds. */
@Stable
class FlyingHeartsState {
    internal class Heart(
        val mine: Boolean,
        /** Where it starts, from its own side (0) to the middle (1). */
        val x: Float,
        val size: Float,
        val sway: Float,
        val delay: Float,
        val key: Long,
    )

    internal val hearts = mutableStateListOf<Heart>()
    private var count = 0L

    /** [mine] go up from my side in violet and rose, the others from my partner's. */
    fun send(mine: Boolean) {
        repeat(EACH) { i ->
            val spread = SPREAD[((count + i) % SPREAD.size).toInt()]
            hearts +=
                Heart(mine, spread, SIZES[i], if (i % 2 == 0) spread else -spread, i * STAGGER, count * EACH + i)
        }
        count++
        while (hearts.size > MOST) hearts.removeAt(0)
    }

    private companion object {
        const val EACH = 4
        const val MOST = 40
        const val STAGGER = 0.09f
        val SIZES = listOf(30f, 18f, 24f, 14f)
        val SPREAD = listOf(0.22f, 0.62f, 0.4f, 0.84f, 0.12f, 0.52f, 0.72f)
    }
}

private const val HEART_FLIGHT = 3200
private const val APPEAR = 0.12f
private const val FADE_FROM = 0.55f
private const val HEART_ALPHA = 0.9f
private const val TILT = 14f

/**
 * Lets the hearts of [state] rise over whatever lies below (Listen together): mine from the left, my partner's from
 * the right, the way our faces stand. With animations turned off they appear in place and go again.
 */
@Composable
fun FlyingHearts(
    state: FlyingHeartsState,
    modifier: Modifier = Modifier,
) {
    val enabled = rememberAnimationsEnabled()
    Box(modifier.clearAndSetSemantics {}) {
        state.hearts.forEach { heart ->
            key(heart.key) { Flight(heart, enabled, onGone = { state.hearts.remove(heart) }) }
        }
    }
}

@Composable
private fun BoxScope.Flight(
    heart: FlyingHeartsState.Heart,
    enabled: Boolean,
    onGone: () -> Unit,
) {
    val c = FloveTheme.colors
    val ink = remember(c) { SceneInk(c) }
    val at = remember { Animatable(0f) }
    LaunchedEffect(heart) {
        at.animateTo(1f, tween(HEART_FLIGHT, (heart.delay * HEART_FLIGHT).toInt(), LinearOutSlowInEasing))
        onGone()
    }
    val color =
        if (heart.key % 2 == 0L) {
            c.rose
        } else if (heart.mine) {
            c.violet2
        } else {
            c.blush
        }
    Canvas(Modifier.matchParentSize()) {
        val t = at.value
        if (t <= 0f) return@Canvas
        val dp = 1.dp.toPx()
        val seen = minOf(t / APPEAR, (1f - t) / (1f - FADE_FROM), 1f)
        val half = size.width / 2
        val start = if (heart.mine) half * heart.x else size.width - half * heart.x
        val sway = if (enabled) 26f * dp * heart.sway * sin(t * 2 * PI).toFloat() else 0f
        val y = size.height * (1f - (if (enabled) t else HEART_REST) * 0.95f)
        val grown = if (enabled) lerp(0.4f, 1f, (t / APPEAR).coerceAtMost(1f)) else 1f
        rotate(if (enabled) TILT * sin(t * 2 * PI).toFloat() * heart.sway else 0f, Offset(start + sway, y)) {
            with(
                ink,
            ) { heart(Offset(start + sway, y), heart.size * dp * grown, color.copy(alpha = HEART_ALPHA * seen)) }
        }
    }
}

private const val HEART_REST = 0.5f
