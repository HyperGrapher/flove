package com.hypergrapher.flove.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode

/**
 * A 135° (top-left to bottom-right, CSS style) linear gradient that follows the size of what it paints,
 * so the angle looks the same on a wide button and a square tile.
 */
private class DiagonalGradient(
    private val stops: List<Pair<Float, Color>>,
) : ShaderBrush() {
    override fun createShader(size: Size) =
        LinearGradientShader(
            from = Offset.Zero,
            to = Offset(size.width, size.height),
            colors = stops.map { it.second },
            colorStops = stops.map { it.first },
            tileMode = TileMode.Clamp,
        )
}

/** Gradients from docs/design/03-design-system.md §2. */
@Immutable
object FloveBrushes {
    /** Primary actions, progress, selected states. */
    val love: Brush =
        DiagonalGradient(listOf(0f to Color(0xFFE8457A), 0.52f to Color(0xFFC04BC0), 1f to Color(0xFF8B5CF6)))

    /** Premium only. */
    val warm: Brush =
        DiagonalGradient(listOf(0f to Color(0xFFFF9A76), 0.6f to Color(0xFFE8457A), 1f to Color(0xFFB83C9E)))

    /** Hero backdrops. */
    val night: Brush = Brush.verticalGradient(listOf(Color(0xFF1B1430), Color(0xFF0B0A10)))

    /** Tonight: an indigo glow from the top, laid over [night]. */
    val tonightGlow: Brush =
        Brush.verticalGradient(listOf(Color(0xFF818CF8).copy(alpha = 0.35f), Color.Transparent))

    /** Text over a photo (mockup `.otd`): the bottom of the photo darkens to 90%. */
    val photoScrim: Brush = Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6080710)))

    /** The cover of a memory (mockup `.cover`): a shade under the status bar, fading into the page at the bottom. */
    val coverFade: Brush =
        Brush.verticalGradient(
            0f to Color(0x59000000),
            0.3f to Color.Transparent,
            0.6f to Color.Transparent,
            1f to Color(0xFF0B0A10),
        )

    /** Default avatar fill for "me". */
    val avatarMe: Brush = DiagonalGradient(listOf(0f to Color(0xFFA78BFA), 1f to Color(0xFF6D3FD6)))

    /** Default avatar fill for the partner. */
    val avatarPartner: Brush = DiagonalGradient(listOf(0f to Color(0xFFFF7FA8), 1f to Color(0xFFD63A73)))

    /** Tinted card: an accent at 16% fading into the card colour at 55% (160° in the mockups). */
    fun accentCard(
        accent: Color,
        card: Color,
    ): Brush = DiagonalGradient(listOf(0f to accent.copy(alpha = 0.16f), 0.55f to card, 1f to card))
}
