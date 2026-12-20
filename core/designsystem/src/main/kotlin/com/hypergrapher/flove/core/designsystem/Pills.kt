package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

enum class FlovePillTone { Neutral, Rose, Violet, Mint, Amber, Premium }

/**
 * Status label such as "Waiting for Deniz" or "Premium": 30 dp, 12.5 sp, 600. [iconTint] colours the icon when it is
 * not
 * the label colour (the streak flame, the freeze snowflake); [onClick] makes the pill a button.
 */
@Composable
fun FlovePill(
    text: String,
    modifier: Modifier = Modifier,
    tone: FlovePillTone = FlovePillTone.Neutral,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = FloveTheme.colors
    val (fill: Brush, content: Color, border: Color?) =
        when (tone) {
            FlovePillTone.Neutral -> Triple(SolidColor(c.fillSoft), c.text2, c.line)
            FlovePillTone.Rose -> Triple(SolidColor(c.roseSoft), c.roseText, c.roseLine)
            FlovePillTone.Violet -> Triple(SolidColor(c.violetSoft), c.violetText, c.violetLine)
            FlovePillTone.Mint -> Triple(SolidColor(c.mint.copy(alpha = 0.14f)), c.mint, c.mint.copy(alpha = 0.35f))
            FlovePillTone.Amber -> Triple(SolidColor(c.amber.copy(alpha = 0.14f)), c.amber, c.amber.copy(alpha = 0.35f))
            FlovePillTone.Premium -> Triple(FloveBrushes.warm, c.onAccent, null)
        }
    Row(
        modifier =
            modifier
                .height(30.dp)
                .clip(CircleShape)
                .background(fill)
                .then(if (border != null) Modifier.border(1.dp, border, CircleShape) else Modifier)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(horizontal = FloveTheme.spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = iconTint ?: content)
        Text(text, style = FloveTheme.type.pill, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Filter chip, 36 dp. Selected = `text` fill with `bg` text and a rose count bubble. */
@Composable
fun FloveChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    icon: ImageVector? = null,
) {
    val c = FloveTheme.colors
    val content = if (selected) c.bg else c.text2
    Row(
        modifier =
            modifier
                .height(36.dp)
                .clip(CircleShape)
                .background(if (selected) c.text else c.fillSoft)
                .border(1.dp, if (selected) Color.Transparent else c.line2, CircleShape)
                .clickable(role = Role.Tab, onClick = onClick)
                .semantics { this.selected = selected }
                .padding(horizontal = FloveTheme.spacing.s4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = content)
        Text(text, style = FloveTheme.type.chip, color = content, maxLines = 1)
        if (count != null) FloveBadge(count = count, tinted = !selected)
    }
}

/** Rose count bubble, at least 18 dp, 10.5 sp 800. Used on the tab bar and icon buttons. */
@Composable
fun FloveBadge(
    count: Int,
    modifier: Modifier = Modifier,
    tinted: Boolean = false,
) {
    val c = FloveTheme.colors
    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                .clip(CircleShape)
                .background(if (tinted) c.card2 else c.rose)
                .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > MAX_BADGE) "$MAX_BADGE+" else count.toString(),
            style = FloveTheme.type.badge,
            color = if (tinted) c.text2 else c.onAccent,
            maxLines = 1,
        )
    }
}

private const val MAX_BADGE = 99

enum class DotTone { Rose, Mint, Violet, Dim }

/** 8 dp status dot: rose = unread, mint = online, violet, dim. */
@Composable
fun Dot(
    modifier: Modifier = Modifier,
    tone: DotTone = DotTone.Rose,
) {
    val c = FloveTheme.colors
    val color =
        when (tone) {
            DotTone.Rose -> c.rose
            DotTone.Mint -> c.mint
            DotTone.Violet -> c.violet2
            DotTone.Dim -> c.text3
        }
    Box(modifier.size(8.dp).background(color, CircleShape))
}

/**
 * Floating glass pill for a day or section label. Fades in and out with [visible];
 * place it inside a [BoxScope] and align it with the modifier.
 */
@Composable
fun BoxScope.DatePill(
    text: String,
    visible: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val animated = rememberAnimationsEnabled()
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (animated) fadeIn() else EnterTransition.None,
        exit = if (animated) fadeOut() else ExitTransition.None,
    ) {
        GlassSurface(shape = RoundedCornerShape(FloveTheme.radii.full)) {
            Row(
                Modifier.padding(horizontal = FloveTheme.spacing.s3, vertical = FloveTheme.spacing.s2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = FloveTheme.colors.violet2)
                Text(text, style = FloveTheme.type.pill, color = FloveTheme.colors.text, maxLines = 1)
            }
        }
    }
}
