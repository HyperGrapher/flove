package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private const val PULSE_MILLIS = 1200
private const val PULSE_PEAK = 1.06f

/**
 * A slow heartbeat (review M19 M2). [allowed] false keeps it still (screenshots); it also rests while it is off screen
 * and with animations off. The size is read in the layer only, so a beat never recomposes anything.
 */
private fun Modifier.heartbeat(allowed: Boolean): Modifier =
    composed {
        var visible by remember { mutableStateOf(false) }
        val running = allowed && visible && rememberAnimationsEnabled()
        // one loop is a beat out and back
        val phase = rememberLoop(PULSE_MILLIS * 2, running)
        onVisible { visible = it }.graphicsLayer {
            val scale = keyframe(phase.floatValue, FastOutSlowInEasing, 0f to 1f, 0.5f to PULSE_PEAK, 1f to 1f)
            scaleX = scale
            scaleY = scale
        }
    }

/**
 * The hero heart of Home (mockup `04-home.html`): 58 dp between the two avatars, rose at 22% with a blush border and
 * a soft pulse. [pulse] false keeps it still; it rests by itself while it is scrolled out of sight.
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
            .heartbeat(pulse)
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
            .heartbeat(pulse)
            .roundGlow(rose)
            .background(FloveBrushes.love, shape)
            .semantics { this.contentDescription = contentDescription }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
    }
}

/**
 * Rose light under a round button. Drawn, because a coloured shadow leaves a dark notch on some phones. The gradient is
 * made once per size and colour (review design polish L1).
 */
private fun Modifier.roundGlow(color: Color): Modifier =
    drawWithCache {
        val at = Offset(size.width / 2, size.height / 2 + size.height * 0.12f)
        val radius = size.minDimension * 0.85f
        val light = Brush.radialGradient(listOf(color.copy(alpha = 0.55f), Color.Transparent), at, radius)
        onDrawBehind { drawCircle(light, radius, at) }
    }
