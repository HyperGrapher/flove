package com.hypergrapher.flove.core.designsystem

import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private const val PRESSED_SCALE = 0.97f
private const val GLOW_ALPHA = 0.55f
private const val APPEAR_SLIDE_DP = 8
private const val FLOAT_DISTANCE_DP = 6
private const val FLOAT_MILLIS = 2500

/** True unless the system "remove animations" setting (animator duration scale 0) is on. */
@Composable
fun rememberAnimationsEnabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
}

/** Scales the element down a little while it is pressed (120 ms). */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = PRESSED_SCALE,
): Modifier =
    composed {
        val pressed by interactionSource.collectIsPressedAsState()
        val animate = rememberAnimationsEnabled()
        val scale by animateFloatAsState(
            targetValue = if (pressed) pressedScale else 1f,
            animationSpec = tween(if (animate) FloveMotion.FAST else 0),
            label = "pressScale",
        )
        graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    }

/**
 * Soft coloured glow instead of a hard shadow (§2). API 28+ tints the platform shadow; API 26 to 27 draw a
 * soft rounded-rectangle fade behind the element.
 */
fun Modifier.floveGlow(
    color: Color,
    shape: Shape,
    radius: Dp = 30.dp,
    alpha: Float = GLOW_ALPHA,
): Modifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        shadow(
            radius / 2,
            shape,
            clip = false,
            ambientColor = color.copy(alpha = alpha / 2),
            spotColor = color.copy(alpha = alpha),
        )
    } else {
        // Review M20: layered soft rounded rectangles that follow the element (a full-width button used to get a
        // huge round halo). Each layer is a little larger and fainter than the one before.
        drawBehind {
            val outline = shape.createOutline(size, layoutDirection, this)
            val corner =
                when (outline) {
                    is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
                    else -> 0f
                }
            val reach = radius.toPx() / 2
            repeat(GLOW_LAYERS) { layer ->
                val grow = reach * (layer + 1) / GLOW_LAYERS
                drawRoundRect(
                    color = color.copy(alpha = alpha / 2 / GLOW_LAYERS),
                    topLeft = Offset(-grow, -grow + reach / 2),
                    size = Size(size.width + grow * 2, size.height + grow * 2),
                    cornerRadius = CornerRadius(corner + grow),
                )
            }
        }
    }

private const val GLOW_LAYERS = 10

/** Fades and slides content up by 8 dp, 40 ms later for each of the first six items. */
fun Modifier.staggeredAppear(index: Int): Modifier =
    composed {
        val animate = rememberAnimationsEnabled()
        var shown by remember { mutableStateOf(!animate) }
        LaunchedEffect(Unit) {
            if (animate) {
                delay(index.coerceAtMost(FloveMotion.STAGGER_ITEMS) * FloveMotion.STAGGER.toLong())
                shown = true
            }
        }
        val progress by animateFloatAsState(
            targetValue = if (shown) 1f else 0f,
            animationSpec = tween(FloveMotion.MEDIUM, easing = FloveMotion.standard),
            label = "appear",
        )
        graphicsLayer {
            alpha = progress
            translationY = (1f - progress) * APPEAR_SLIDE_DP.dp.toPx()
        }
    }

/** Gentle 5 s up-and-down loop for hero art; stands still while off screen or with animations off. */
fun Modifier.floaty(): Modifier =
    composed {
        val animate = rememberAnimationsEnabled()
        var visible by remember { mutableStateOf(false) }
        val transition = rememberInfiniteTransition(label = "floaty")
        val offset by transition.animateFloat(
            initialValue = 0f,
            targetValue = if (animate && visible) 1f else 0f,
            animationSpec = infiniteRepeatable(tween(FLOAT_MILLIS, easing = FloveMotion.standard), RepeatMode.Reverse),
            label = "floatyOffset",
        )
        onGloballyPositioned { visible = true }.graphicsLayer { translationY = -offset * FLOAT_DISTANCE_DP.dp.toPx() }
    }

/**
 * The partner's hidden value (docs/design/04-screens.md, Tonight): blurred and locked until I rate, then it eases into
 * view. On API 30 and below there is no blur, so the caller shows a lock strip instead of the value (see
 * [revealBlurSupported]).
 */
fun Modifier.revealBlur(locked: Boolean): Modifier =
    composed {
        val animate = rememberAnimationsEnabled()
        val target = if (locked && revealBlurSupported()) RevealBlur else 0.dp
        val radius by animateDpAsState(
            targetValue = target,
            animationSpec = tween(if (animate) FloveMotion.SLOW else 0),
            label = "reveal-blur",
        )
        if (radius == 0.dp) this else blur(radius)
    }

/** Blur needs API 31; below it the partner's value is never drawn (a lock strip stands in for it). */
fun revealBlurSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

private val RevealBlur = 8.dp

private const val DASH_PX = 16f

/**
 * A dashed outline in [color] on [shape], for empty slots: the side a partner has not written, the add-photo tile
 * (mockup `12-memory.html` `.side` dashed). Drawn behind the content.
 */
fun Modifier.dashedBorder(
    shape: Shape,
    color: Color,
): Modifier =
    drawBehind {
        drawOutline(
            outline = shape.createOutline(size, layoutDirection, this),
            color = color,
            style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH_PX, DASH_PX))),
        )
    }
