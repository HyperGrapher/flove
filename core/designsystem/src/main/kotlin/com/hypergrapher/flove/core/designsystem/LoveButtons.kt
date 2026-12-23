package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private const val PULSE_MILLIS = 1200
private const val PULSE_PEAK = 1.06f

/** A slow heartbeat; with [active] false it stands still (off screen, or in screenshots). */
@Composable
private fun pulseScale(active: Boolean): Float {
    if (!active || !rememberAnimationsEnabled()) return 1f
    val transition = rememberInfiniteTransition(label = "pulse")
    val scale by transition.animateFloat(
        initialValue = 1f,
        targetValue = PULSE_PEAK,
        animationSpec = infiniteRepeatable(tween(PULSE_MILLIS), RepeatMode.Reverse),
        label = "pulseScale",
    )
    return scale
}

/**
 * The hero heart of Home (mockup `04-home.html`): 58 dp between the two avatars, rose at 22% with a blush border and
 * a soft pulse. [pulse] is false when the heart is scrolled out of sight.
 */
@Composable
fun HeroHeart(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pulse: Boolean = true,
) {
    val c = FloveTheme.colors
    Box(
        modifier
            .size(58.dp)
            .scale(pulseScale(pulse))
            .background(c.bg, CircleShape)
            .background(c.rose.copy(alpha = 0.22f), CircleShape)
            .border(1.dp, c.blush.copy(alpha = 0.35f), CircleShape)
            .semantics { this.contentDescription = contentDescription }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(FloveIcons.HeartFilled, contentDescription = null, tint = c.blush, modifier = Modifier.size(28.dp))
    }
}

/**
 * The large love button ("Thinking of you", mockup `.tap .big`): 56 dp, love gradient, rose glow. [icon] and [shape]
 * make the same button the "Add memory" square of Memories (mockup `11-memories.html` `.fab`, radius `xl`).
 */
@Composable
fun BigLoveButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pulse: Boolean = true,
    icon: ImageVector = FloveIcons.HeartFilled,
    shape: Shape = CircleShape,
) {
    val rose = FloveTheme.colors.rose
    Box(
        modifier
            .size(56.dp)
            .scale(pulseScale(pulse))
            .drawBehind { roundGlow(rose) }
            .background(FloveBrushes.love, shape)
            .semantics { this.contentDescription = contentDescription }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
    }
}

/** Rose light under a round button. Drawn, because a coloured shadow leaves a dark notch on some phones. */
private fun DrawScope.roundGlow(color: Color) {
    val at = center.copy(y = center.y + size.height * 0.12f)
    val radius = size.minDimension * 0.85f
    drawCircle(
        Brush.radialGradient(listOf(color.copy(alpha = 0.55f), Color.Transparent), at, radius),
        radius,
        at,
    )
}
