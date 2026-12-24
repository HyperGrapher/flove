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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.games.ArtBackground
import com.hypergrapher.flove.core.designsystem.games.ArtScrim
import com.hypergrapher.flove.core.designsystem.games.hasArt
import com.hypergrapher.flove.core.designsystem.games.stars

enum class FloveCardVariant { Default, Large, Flat, Violet, Rose, Indigo, Warm }

private const val CARD_PRESSED_SCALE = 0.985f
private const val GLASS_ALPHA_OLD = 0.92f
private const val GLASS_ALPHA_NEW = 0.78f
private const val LIGHT = 0.20f
private const val LIGHT_FAR = 0.07f
private const val LIGHT_BORDER = 0.30f
private const val LIGHT_PLAIN = 0.07f

/**
 * Card: the `card` fill with soft light falling in from the top end corner and a faint second light opposite, a
 * hairline border, radius `card`, padding `s4`. The light has the colour of [variant], or of [accent] when the card is
 * about one kind of thing (a mood, an event kind); a plain card has the faintest violet. [edge] adds the coloured
 * stripe that marks a row as being about that colour. [scene] sits at the end of the card, centred (a `SceneArt`).
 */
@Composable
fun FloveCard(
    modifier: Modifier = Modifier,
    variant: FloveCardVariant = FloveCardVariant.Default,
    onClick: (() -> Unit)? = null,
    accent: Color? = null,
    edge: Boolean = false,
    /** The night cards: a few faint stars in the light. */
    stars: Boolean = false,
    /** A background image by its name in `art/README.md`, once it exists; until then the card is light only. */
    art: String? = null,
    /** Drawn over the card's light and under everything else, to its edges. */
    background: (@Composable BoxScope.() -> Unit)? = null,
    padding: Dp = if (variant == FloveCardVariant.Large) FloveTheme.spacing.s5 else FloveTheme.spacing.s4,
    scene: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = FloveTheme.colors
    val shape =
        RoundedCornerShape(if (variant == FloveCardVariant.Large) FloveTheme.radii.x2l else FloveTheme.radii.card)
    val light = accent ?: variant.light()
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .then(if (onClick != null) Modifier.pressScale(interaction, CARD_PRESSED_SCALE) else Modifier)
                .cardLight(shape, light, flat = variant == FloveCardVariant.Flat)
                .then(if (stars && light != null) Modifier.drawBehind { stars(light) } else Modifier)
                .then(if (edge && light != null) Modifier.lightEdge(light) else Modifier)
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
                ),
        propagateMinConstraints = true,
    ) {
        if (hasArt(art)) ArtBackground(art, light ?: c.violet2, Modifier.matchParentSize(), ArtScrim.Start)
        background?.invoke(this)
        Box(Modifier.padding(padding)) {
            content()
            if (scene != null && !hasArt(art)) {
                Box(Modifier.align(Alignment.CenterEnd), content = scene)
            }
        }
    }
}

@Composable
private fun FloveCardVariant.light(): Color? {
    val c = FloveTheme.colors
    return when (this) {
        FloveCardVariant.Violet -> c.violet2
        FloveCardVariant.Rose -> c.rose
        FloveCardVariant.Indigo -> c.indigo
        FloveCardVariant.Warm -> c.peach
        else -> null
    }
}

/** The surface of every card and tile outside the games: clip, base, light in [light] and the border. */
@Composable
internal fun Modifier.cardLight(
    shape: Shape,
    light: Color?,
    flat: Boolean = false,
): Modifier {
    val c = FloveTheme.colors
    return when {
        flat -> {
            clip(shape).background(c.bg2).border(1.dp, c.line, shape)
        }

        light == null -> {
            glowSurface(shape, c.card, c.line, Glow(c.violet2.copy(alpha = LIGHT_PLAIN), 1f, 0f, 1f, 1f))
        }

        else -> {
            glowSurface(
                shape,
                c.card,
                light.copy(alpha = LIGHT_BORDER),
                Glow(light.copy(alpha = LIGHT), 1f, 0f, 1.1f, 1.1f),
                Glow(light.copy(alpha = LIGHT_FAR), 0f, 1f, 0.9f, 0.9f),
            )
        }
    }
}

/** The 3 dp stripe down the start edge of a card (mockup `.round`): what the row is about, in one colour. */
internal fun Modifier.lightEdge(color: Color): Modifier =
    drawBehind {
        val width = 3.dp.toPx()
        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
        drawRect(color, Offset(x, 0f), Size(width, size.height))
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
