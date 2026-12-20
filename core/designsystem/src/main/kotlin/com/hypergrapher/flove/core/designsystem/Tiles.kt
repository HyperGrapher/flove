package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * A door on the Us tab ("Our space", 14-us.html `.tl`): an icon tile, a bold label and a small line under it. A
 * [premium] tag sits in the corner for the features that need the subscription. Tiles come three to a row.
 */
@Composable
fun SpaceTile(
    icon: ImageVector,
    tint: Color,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    premium: Boolean = false,
    premiumText: String = "",
    onClick: () -> Unit,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    Box(
        modifier
            .clip(shape)
            .background(c.card)
            .border(1.dp, c.line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(FloveTheme.spacing.s3),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
            IconTile(icon, tint = tint)
            Text(
                title,
                style = FloveTheme.type.small.copy(fontWeight = FontWeight.Bold),
                color = c.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = FloveTheme.type.caption,
                    color = c.text3,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (premium) {
            PremiumTag(Modifier.align(Alignment.TopEnd), text = premiumText)
        }
    }
}

/** The small "Premium" tag on a tile: 20 dp, the warm gradient, white text (`FloveBrushes.warm` is premium only). */
@Composable
fun PremiumTag(
    modifier: Modifier = Modifier,
    text: String,
) {
    Box(
        modifier
            .height(PremiumTagHeight)
            .clip(CircleShape)
            .background(FloveBrushes.warm)
            .padding(horizontal = FloveTheme.spacing.s2),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = FloveTheme.type.badge, color = FloveTheme.colors.onAccent, maxLines = 1)
    }
}

/**
 * A counter for "Together so far" (14-us.html): a big value, in the love gradient unless [accent] names a colour, and a
 * caption under it. Two of them sit side by side.
 */
@Composable
fun StatTile(
    value: String,
    caption: String,
    modifier: Modifier = Modifier,
    accent: Color? = null,
) {
    val c = FloveTheme.colors
    Column(
        modifier
            .clip(RoundedCornerShape(FloveTheme.radii.xl))
            .background(c.card)
            .border(1.dp, c.line, RoundedCornerShape(FloveTheme.radii.xl))
            .padding(FloveTheme.spacing.s4),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1),
    ) {
        if (accent == null) {
            GradientText(value, style = FloveTheme.type.title, modifier = Modifier.fillMaxWidth())
        } else {
            Text(value, style = FloveTheme.type.title, color = accent, textAlign = TextAlign.Center)
        }
        Text(caption, style = FloveTheme.type.caption, color = c.text3, textAlign = TextAlign.Center)
    }
}

private val PremiumTagHeight = 20.dp
