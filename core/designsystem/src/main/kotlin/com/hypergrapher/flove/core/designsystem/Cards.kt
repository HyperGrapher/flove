package com.hypergrapher.flove.core.designsystem

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

enum class FloveCardVariant { Default, Large, Flat, Violet, Rose, Indigo, Warm }

private const val CARD_PRESSED_SCALE = 0.985f
private const val GLASS_ALPHA_OLD = 0.92f
private const val GLASS_ALPHA_NEW = 0.78f

/**
 * Card: `card` fill, 1 dp `line` border, radius `xl`, padding `s4`. [asset] is an optional image at the right edge
 * (92 dp, 72 dp on compact screens, rotated 6°, partly outside the card).
 */
@Composable
fun FloveCard(
    modifier: Modifier = Modifier,
    variant: FloveCardVariant = FloveCardVariant.Default,
    onClick: (() -> Unit)? = null,
    asset: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(if (variant == FloveCardVariant.Large) FloveTheme.radii.x2l else FloveTheme.radii.xl)
    val accent =
        when (variant) {
            FloveCardVariant.Violet -> c.violet2
            FloveCardVariant.Rose -> c.rose
            FloveCardVariant.Indigo -> c.indigo
            FloveCardVariant.Warm -> c.peach
            else -> null
        }
    val interaction = remember { MutableInteractionSource() }
    val padding = if (variant == FloveCardVariant.Large) FloveTheme.spacing.s5 else FloveTheme.spacing.s4
    Box(
        modifier =
            modifier
                .then(if (onClick != null) Modifier.pressScale(interaction, CARD_PRESSED_SCALE) else Modifier)
                .clip(shape)
                .then(
                    if (accent != null) {
                        Modifier.background(FloveBrushes.accentCard(accent, c.card))
                    } else {
                        Modifier.background(if (variant == FloveCardVariant.Flat) c.bg2 else c.card)
                    },
                ).border(1.dp, if (accent != null) accent.copy(alpha = 0.32f) else c.line, shape)
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Button,
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    },
                ).padding(padding),
    ) {
        content()
        if (asset != null) {
            Box(Modifier.align(Alignment.CenterEnd), content = asset)
        }
    }
}

/**
 * Surface for overlays on images (date pill, map controls). Compose cannot blur what is behind a view, so both
 * API ranges draw a translucent `surface` with a white 12% border; API 31+ is a little more see-through.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(FloveTheme.radii.lg),
    content: @Composable BoxScope.() -> Unit,
) {
    val alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) GLASS_ALPHA_NEW else GLASS_ALPHA_OLD
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(FloveTheme.colors.surface.copy(alpha = alpha))
                .border(1.dp, Color.White.copy(alpha = 0.12f), shape),
        content = content,
    )
}
