package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val BURST_MILLIS = 1200
private const val HEARTS = 12
private const val RISE_BIAS = 0.35f

/**
 * One-off celebration: hearts fly outward from the centre and fade, at most 1.2 s. Runs again each time [trigger]
 * changes; draws nothing when the system "remove animations" setting is on.
 */
@Composable
fun HeartBurst(
    trigger: Int,
    modifier: Modifier = Modifier,
    radius: Dp = 120.dp,
) {
    val animate = rememberAnimationsEnabled()
    val progress = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (animate && trigger > 0) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(BURST_MILLIS, easing = LinearEasing))
        }
    }
    if (!animate || progress.value >= 1f) return
    val rose = FloveTheme.colors.rose
    val blush = FloveTheme.colors.blush
    Box(modifier.size(radius * 2), contentAlignment = Alignment.Center) {
        repeat(HEARTS) { i ->
            val angle = 2 * PI * i / HEARTS
            val eased = FloveMotion.standard.transform(progress.value)
            Icon(
                imageVector = FloveIcons.HeartFilled,
                contentDescription = null,
                tint = if (i % 2 == 0) rose else blush,
                modifier =
                    Modifier
                        .size(if (i % 3 == 0) 24.dp else 16.dp)
                        .graphicsLayer {
                            translationX = (cos(angle) * radius.toPx() * eased).toFloat()
                            translationY =
                                (sin(angle) * radius.toPx() * eased).toFloat() - RISE_BIAS * radius.toPx() * eased
                            alpha = 1f - progress.value
                            val s = 0.6f + 0.6f * eased
                            scaleX = s
                            scaleY = s
                        },
            )
        }
    }
}
