package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class FloveButtonVariant { Primary, Light, Tonal, Soft, Violet, Ghost, Danger, Premium }

enum class FloveButtonSize(
    internal val height: Dp,
    internal val horizontal: Dp,
    internal val icon: Dp,
) {
    Small(36.dp, 14.dp, 16.dp),
    Medium(48.dp, 20.dp, 18.dp),
    Large(56.dp, 24.dp, 20.dp),
}

private const val DISABLED_ALPHA = 0.4f

private data class ButtonLook(
    val fill: Brush?,
    val content: Color,
    val border: Color?,
    val glow: Color?,
)

@Composable
private fun buttonLook(variant: FloveButtonVariant): ButtonLook {
    val c = FloveTheme.colors
    return when (variant) {
        FloveButtonVariant.Primary -> ButtonLook(FloveBrushes.love, c.onAccent, null, c.rose)
        FloveButtonVariant.Light -> ButtonLook(SolidColor(c.text), c.bg, null, null)
        FloveButtonVariant.Tonal -> ButtonLook(SolidColor(c.fillSoft), c.text, c.line2, null)
        FloveButtonVariant.Soft -> ButtonLook(SolidColor(c.roseSoft), c.roseText, c.roseLine, null)
        FloveButtonVariant.Violet -> ButtonLook(SolidColor(c.violetSoft), c.violetText, c.violetLine, null)
        FloveButtonVariant.Ghost -> ButtonLook(null, c.text2, null, null)
        FloveButtonVariant.Danger -> ButtonLook(SolidColor(c.errorSoft), c.error, c.error.copy(alpha = 0.35f), null)
        FloveButtonVariant.Premium -> ButtonLook(FloveBrushes.warm, c.onAccent, null, c.peach)
    }
}

/** The one button family: pill shape, eight variants, three heights (§5). */
@Composable
fun FloveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: FloveButtonVariant = FloveButtonVariant.Primary,
    size: FloveButtonSize = FloveButtonSize.Medium,
    leadingIcon: ImageVector? = null,
    loading: Boolean = false,
    enabled: Boolean = true,
    /** Null tints the icon like the label; [Color.Unspecified] keeps the icon's own colours (brand logos). */
    leadingIconTint: Color? = null,
) {
    val look = buttonLook(variant)
    val shape = CircleShape
    val interaction = remember { MutableInteractionSource() }
    val labelStyle = if (size == FloveButtonSize.Small) FloveTheme.type.small else FloveTheme.type.label
    val horizontal = if (variant == FloveButtonVariant.Ghost) FloveTheme.spacing.s3 else size.horizontal
    Box(
        modifier =
            modifier
                .pressScale(interaction)
                .alpha(if (enabled) 1f else DISABLED_ALPHA)
                .then(if (look.glow != null && enabled) Modifier.floveGlow(look.glow, shape) else Modifier)
                .clip(shape)
                .then(if (look.fill != null) Modifier.background(look.fill) else Modifier)
                .then(if (look.border != null) Modifier.border(BorderStroke(1.dp, look.border), shape) else Modifier)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled && !loading,
                    role = Role.Button,
                    onClick = onClick,
                ).defaultMinSize(minHeight = size.height)
                .padding(horizontal = horizontal),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.alpha(if (loading) 0f else 1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2, Alignment.CenterHorizontally),
        ) {
            if (leadingIcon != null) {
                Icon(
                    leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(size.icon),
                    tint =
                        leadingIconTint ?: look.content,
                )
            }
            Text(text, style = labelStyle, color = look.content, maxLines = 2)
        }
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = look.content,
                strokeWidth = 2.dp,
            )
        }
    }
}

/** 44 dp circle inside a 48 dp touch target; optionally filled and with an unread badge. */
@Composable
fun FloveIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    badgeCount: Int = 0,
    tint: Color = FloveTheme.colors.text,
    enabled: Boolean = true,
) {
    val c = FloveTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .size(48.dp)
                .pressScale(interaction)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ).semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(44.dp)
                    .then(
                        if (filled) {
                            Modifier
                                .background(c.fillFaint, CircleShape)
                                .border(1.dp, c.line, CircleShape)
                        } else {
                            Modifier
                        },
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = tint)
        }
        if (badgeCount > 0) {
            FloveBadge(count = badgeCount, modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp))
        }
    }
}

internal val PillShape = RoundedCornerShape(50)
