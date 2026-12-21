package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.cos

/**
 * The letter's envelope, drawn from tokens: a rose back, a peach pocket, the flap with a wax seal. [open] turns the
 * flap back over the top edge and lets the letter rise out, over [FloveMotion.ENVELOPE]; with animations off it snaps.
 */
@Composable
fun LetterEnvelope(
    open: Boolean,
    modifier: Modifier = Modifier,
    width: Dp = FloveTheme.sizes.letterEnvelope,
) {
    val colors = FloveTheme.colors
    val animate = rememberAnimationsEnabled()
    val progress by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec =
            if (animate) {
                tween(
                    durationMillis = FloveMotion.ENVELOPE,
                    easing = FloveMotion.standard,
                )
            } else {
                snap()
            },
        label = "letter envelope",
    )
    Canvas(modifier.size(width, width * ENVELOPE_RATIO)) {
        val w = size.width
        val h = size.height
        val bodyTop = h * BODY_TOP
        val flapDepth = h * FLAP_DEPTH
        val flapApexY = bodyTop + flapDepth * cos(progress.toDouble() * PI).toFloat()
        val flap =
            Path().apply {
                moveTo(0f, bodyTop)
                lineTo(w, bodyTop)
                lineTo(w / 2f, flapApexY)
                close()
            }
        val flapFirst = progress >= HALF
        drawRoundRect(
            color = colors.rose,
            topLeft = Offset(0f, bodyTop),
            size = Size(w, h - bodyTop),
            cornerRadius = CornerRadius(h * CORNER),
        )
        if (flapFirst) drawPath(flap, colors.peach)
        val paperTop = lerp(h * PAPER_CLOSED_TOP, h * PAPER_OPEN_TOP, progress)
        drawRoundRect(
            color = colors.text,
            topLeft = Offset(w * PAPER_INSET, paperTop),
            size = Size(w * (1f - 2f * PAPER_INSET), h * PAPER_BOTTOM - paperTop),
            cornerRadius = CornerRadius(h * CORNER / 2f),
        )
        val pocket =
            Path().apply {
                moveTo(0f, bodyTop)
                lineTo(w / 2f, h * POCKET_APEX)
                lineTo(w, bodyTop)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
        // The pocket is rose like the back, so the peach flap is the one shape that reads against it.
        drawPath(pocket, colors.rose)
        if (!flapFirst) drawPath(flap, colors.peach)
        val seal = 1f - progress * SEAL_FADE
        if (seal > 0f) {
            val center = Offset(w / 2f, bodyTop + flapDepth * SEAL_AT)
            drawCircle(color = colors.rosePress.copy(alpha = seal), radius = h * SEAL_RADIUS, center = center)
            drawPath(heart(center.x, center.y, h * HEART_SIZE), colors.onAccent.copy(alpha = seal))
        }
    }
}

private fun heart(
    cx: Float,
    cy: Float,
    s: Float,
): Path =
    Path().apply {
        moveTo(cx, cy + s * 0.35f)
        cubicTo(cx - s * 0.9f, cy - s * 0.1f, cx - s * 0.5f, cy - s * 0.75f, cx, cy - s * 0.3f)
        cubicTo(cx + s * 0.5f, cy - s * 0.75f, cx + s * 0.9f, cy - s * 0.1f, cx, cy + s * 0.35f)
        close()
    }

private const val ENVELOPE_RATIO = 0.8f
private const val BODY_TOP = 0.30f
private const val FLAP_DEPTH = 0.34f
private const val POCKET_APEX = 0.62f
private const val PAPER_CLOSED_TOP = 0.60f
private const val PAPER_OPEN_TOP = 0.08f
private const val PAPER_BOTTOM = 0.66f
private const val PAPER_INSET = 0.12f
private const val CORNER = 0.07f
private const val SEAL_AT = 0.42f
private const val SEAL_RADIUS = 0.10f
private const val SEAL_FADE = 2f
private const val HEART_SIZE = 0.10f
private const val HALF = 0.5f
