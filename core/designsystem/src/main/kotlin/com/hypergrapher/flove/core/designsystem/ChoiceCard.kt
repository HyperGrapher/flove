package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** One of a few ways to do something, with a line that explains it (mockup `16-location.html` `.mode`). */
@Composable
fun ChoiceCard(
    title: String,
    body: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color = FloveTheme.colors.sky,
    enabled: Boolean = true,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.card)
    val interaction = remember { MutableInteractionSource() }
    val animate = rememberAnimationsEnabled()
    val on by animateFloatAsState(
        if (selected) 1f else 0f,
        if (animate) spring(0.55f, 500f) else snap(),
        label = "choice",
    )
    val line by animateColorAsState(
        if (selected) accent else c.line,
        tween(if (animate) FloveMotion.MEDIUM else 0),
        label = "line",
    )
    val fill by animateColorAsState(
        if (selected) accent.copy(alpha = 0.13f) else c.fillFaint,
        tween(if (animate) FloveMotion.MEDIUM else 0),
        label = "fill",
    )
    Row(
        modifier
            .fillMaxWidth()
            .pressScale(interaction)
            .clip(shape)
            .background(fill)
            .border(1.dp, line, shape)
            .selectable(selected, interaction, null, enabled, Role.RadioButton, onClick)
            .padding(FloveTheme.spacing.s4),
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) IconTile(icon, tint = if (selected) accent else c.text3, compact = true)
        Column(Modifier.weight(1f)) {
            Text(title, style = FloveTheme.type.label, color = c.text)
            Text(body, style = FloveTheme.type.caption, color = c.text2)
        }
        Box(Modifier.size(22.dp).border(2.dp, if (selected) accent else c.line2, CircleShape), Alignment.Center) {
            Box(
                Modifier
                    .size(12.dp)
                    .graphicsLayer {
                        scaleX = on
                        scaleY = on
                        alpha = on.coerceIn(0f, 1f)
                    }.background(accent, CircleShape),
            )
        }
    }
}
