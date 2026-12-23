package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private const val TINT_FILL = 0.18f
private const val TINT_SOFT = 0.12f
private const val TINT_LINE = 0.40f

/** A small label in [color] with its icon: the kind of a question, on its own card. */
@Composable
fun TonePill(
    text: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .heightIn(min = 28.dp)
            .background(color.copy(alpha = TINT_SOFT), CircleShape)
            .border(1.dp, color.copy(alpha = TINT_LINE), CircleShape)
            .padding(horizontal = FloveTheme.spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, Modifier.size(14.dp), tint = color)
        Text(
            text,
            style = FloveTheme.type.pill,
            color = color.mix(0.7f, Color.White),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** One answer to choose: a letter in a circle that turns into a tick in [color] when it is mine. */
@Composable
fun AnswerOption(
    text: String,
    index: Int,
    selected: Boolean,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.lg)
    val fill by animateColorAsState(
        if (selected) color.copy(alpha = TINT_FILL).over(c.bg2) else c.bg2,
        tween(FloveMotion.MEDIUM),
        label = "optionFill",
    )
    Row(
        modifier
            .fillMaxWidth()
            .choice(selected, onClick)
            .defaultMinSize(minHeight = 56.dp)
            .clip(shape)
            .background(fill)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) color else c.line, shape)
            .padding(horizontal = FloveTheme.spacing.s3, vertical = FloveTheme.spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        Box(
            Modifier
                .size(30.dp)
                .background(if (selected) color else color.copy(alpha = TINT_SOFT), CircleShape)
                .border(1.dp, color.copy(alpha = if (selected) 1f else TINT_LINE), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                ('A' + index).toString(),
                // review M19 L4: the letter is decoration, a screen reader reads the answer and whether it is chosen
                Modifier.graphicsLayer { alpha = if (selected) 0f else 1f }.clearAndSetSemantics {},
                style = FloveTheme.type.pill,
                color = color.mix(0.7f, Color.White),
            )
            Tick(selected)
        }
        Text(text, Modifier.weight(1f), style = FloveTheme.type.label, color = c.text)
    }
}

@Composable
private fun Tick(shown: Boolean) {
    val pop by animateFloatAsState(
        if (shown) 1f else 0f,
        tween(if (shown) FloveMotion.SLOW else FloveMotion.FAST, easing = FloveMotion.spring),
        label = "tick",
    )
    Icon(
        FloveIcons.Check,
        null,
        Modifier.size(18.dp).graphicsLayer {
            scaleX = pop
            scaleY = pop
            alpha = pop.coerceIn(0f, 1f)
        },
        tint = FloveTheme.colors.onAccent,
    )
}

/** Yes or No as a large tile: the thumb tips over when it is chosen. Put two side by side. */
@Composable
fun RowScope.ThumbTile(
    text: String,
    icon: ImageVector,
    selected: Boolean,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    val pop by animateFloatAsState(
        if (selected) 1f else 0f,
        tween(FloveMotion.SLOW, easing = FloveMotion.spring),
        label = "thumb",
    )
    Column(
        modifier
            .weight(1f)
            .choice(selected, onClick)
            .clip(shape)
            .background(if (selected) color.copy(alpha = TINT_FILL).over(c.bg2) else c.bg2)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) color else c.line, shape)
            .padding(vertical = FloveTheme.spacing.s4, horizontal = FloveTheme.spacing.s2),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        Box(
            Modifier.size(48.dp).background(color.copy(alpha = if (selected) 1f else TINT_SOFT), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                null,
                Modifier.size(24.dp).graphicsLayer {
                    rotationZ = THUMB_TIP * pop
                    val s = 1f + THUMB_GROW * pop
                    scaleX = s
                    scaleY = s
                },
                tint = if (selected) c.onAccent else color,
            )
        }
        Text(text, style = FloveTheme.type.label, color = c.text)
    }
}

private const val THUMB_TIP = -12f
private const val THUMB_GROW = 0.12f

@Composable
private fun Modifier.choice(
    selected: Boolean,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return pressScale(interaction).selectable(
        selected = selected,
        interactionSource = interaction,
        indication = null,
        role = Role.RadioButton,
        onClick = onClick,
    )
}

/** The dark strip at the foot of a card: who is where with it, and what to do. */
@Composable
fun CardFoot(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(FloveTheme.radii.lg)
    Row(
        modifier
            .fillMaxWidth()
            .background(FloveTheme.colors.bg.copy(alpha = 0.5f), shape)
            .border(1.dp, FloveTheme.colors.line, shape)
            .padding(horizontal = FloveTheme.spacing.s3, vertical = FloveTheme.spacing.s2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        content = content,
    )
}
