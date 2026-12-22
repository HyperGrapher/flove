package com.hypergrapher.flove.core.designsystem

import android.graphics.Matrix
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The CSS `radial-gradient(<width> <height> at <x> <y>, color, transparent <end>)` of the mockups: an ellipse whose
 * centre and radii are fractions of what it paints.
 */
internal data class Glow(
    val color: Color,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val end: Float = 0.7f,
) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val rx = (size.width * width).coerceAtLeast(1f)
        val ry = (size.height * height).coerceAtLeast(1f)
        val center = Offset(size.width * x, size.height * y)
        return RadialGradientShader(
            center = center,
            radius = rx,
            colors = listOf(color, color.copy(alpha = 0f), color.copy(alpha = 0f)),
            colorStops = listOf(0f, end, 1f),
            tileMode = TileMode.Clamp,
        ).apply { setLocalMatrix(Matrix().apply { setScale(1f, ry / rx, center.x, center.y) }) }
    }
}

/** The CSS `linear-gradient(<degrees>deg, …)`: the gradient line has the CSS length for that angle. */
internal data class AngledGradient(
    val degrees: Float,
    val stops: List<Pair<Float, Color>>,
) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val angle = degrees * PI / 180
        val dx = sin(angle).toFloat()
        val dy = -cos(angle).toFloat()
        val half = (abs(size.width * dx) + abs(size.height * dy)) / 2
        val center = Offset(size.width / 2, size.height / 2)
        return LinearGradientShader(
            from = center - Offset(dx * half, dy * half),
            to = center + Offset(dx * half, dy * half),
            colors = stops.map { it.second },
            colorStops = stops.map { it.first },
        )
    }
}

/** An accent fading into the card colour at 160 degrees, the fill of selected and tinted cards. */
internal fun tintedCard(
    accent: Color,
    alpha: Float,
    card: Color,
    end: Float = 0.7f,
    degrees: Float = 160f,
): Brush = AngledGradient(degrees, listOf(0f to accent.copy(alpha = alpha).over(card), end to card, 1f to card))

/** This colour drawn over an opaque [base]. */
internal fun Color.over(base: Color): Color = copy(alpha = 1f).mix(alpha, base)

/** Clip, base fill, glows on top of it and a hairline border: the surface of every game card. */
internal fun Modifier.glowSurface(
    shape: Shape,
    base: Color,
    border: Color,
    vararg glows: Glow,
): Modifier =
    clip(shape)
        .background(base)
        .then(glows.fold(Modifier as Modifier) { m, glow -> m.background(glow) })
        .border(1.dp, border, shape)

/** The CSS `color-mix(in srgb, this share, other)` of the mockups. */
internal fun Color.mix(
    share: Float,
    other: Color,
): Color = lerp(other, this, share)
