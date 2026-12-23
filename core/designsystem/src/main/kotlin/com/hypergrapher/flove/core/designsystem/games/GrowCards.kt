package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.R
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.floveGlow
import com.hypergrapher.flove.core.designsystem.glowSurface
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.designsystem.pressScale
import com.hypergrapher.flove.core.designsystem.style
import com.hypergrapher.flove.core.designsystem.tintedCard
import kotlin.math.min

// Grow Together: how things feel, the one thing to grow, the wish for it and the week it is tried.

/**
 * How one area feels lately, in four steps from thriving to "wish we had more" (mockup `.rate`). [labels] are the four
 * answers, best first; the server stores 1 to 4. A rated row settles down, so the open ones stand out.
 */
@Composable
fun AreaRater(
    title: String,
    icon: ImageVector,
    value: Int?,
    onRate: (Int) -> Unit,
    labels: List<String>,
    color: Color,
    modifier: Modifier = Modifier,
    index: Int = 0,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    val haptics = LocalHapticFeedback.current
    Column(
        modifier
            .cardIn(index)
            .fillMaxWidth()
            .clip(shape)
            .background(if (value == null) tintedCard(color, 0.07f, c.card) else tintedCard(color, 0f, c.card))
            .border(1.dp, if (value == null) c.line2 else c.line, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, Modifier.size(18.dp), tint = color)
            Text(title, Modifier.weight(1f).semantics { heading() }, style = FloveTheme.type.label, color = c.text)
            if (value != null) Icon(FloveIcons.Check, null, Modifier.size(16.dp), tint = c.mint)
        }
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Max).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            labels.forEachIndexed { i, label ->
                val on = value == i + 1
                val spoken = stringResource(R.string.rate_chip, title, label)
                RateChip(
                    label,
                    on,
                    {
                        if (!on) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRate(i + 1)
                    },
                    color,
                    // TalkBack says which area the step belongs to (L13)
                    Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = spoken },
                )
            }
        }
    }
}

@Composable
private fun RateChip(
    label: String,
    on: Boolean,
    onClick: () -> Unit,
    color: Color,
    modifier: Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(12.dp)
    val interaction = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (on) color.copy(alpha = 0.26f) else c.fillFaint, label = "rate")
    Box(
        modifier
            .pressScale(interaction)
            .selectable(on, interaction, null, role = Role.RadioButton, onClick = onClick)
            .clip(shape)
            .background(fill)
            .border(1.dp, if (on) color else c.line2, shape)
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = FloveTheme.type.mood,
            color = if (on) c.text else c.text2,
            textAlign = TextAlign.Center,
        )
    }
}

/** The one area to grow (mockup `.agrid`): two columns of tiles, one of them picked. */
@Composable
fun AreaPicker(
    areas: List<GameOption>,
    selected: String?,
    onSelect: (String) -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        areas.chunked(2).forEachIndexed { row, pair ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEachIndexed { i, area ->
                    val on = area.key == selected
                    val interaction = remember { MutableInteractionSource() }
                    Row(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .cardIn(row * 2 + i)
                            .then(if (on) Modifier.floveGlow(color, shape, 22.dp, 0.4f) else Modifier)
                            .pressScale(interaction)
                            .selectable(on, interaction, null, role = Role.RadioButton) { onSelect(area.key) }
                            .clip(shape)
                            .background(tintedCard(color, if (on) 0.3f else 0.05f, c.card))
                            .border(1.dp, if (on) color else c.line2, shape)
                            .heightIn(min = 64.dp)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(area.icon, null, Modifier.size(20.dp), tint = color)
                        Text(area.text, Modifier.weight(1f), style = FloveTheme.type.chip, color = c.text)
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

/**
 * "I'd love it if we…" (mockup `.wishbox`): the wish is written into the bubble the partner will see, so it is clear
 * who it is for.
 */
@Composable
fun WishField(
    value: String,
    onChange: (String) -> Unit,
    prefix: String,
    placeholder: String,
    max: Int,
    modifier: Modifier = Modifier,
) {
    // The field keeps its own text and cursor: the value comes back through a flow, late (L11). It is taken over only
    // while nothing was typed, for a wish that arrives after the field did.
    var entry by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    var typed by remember { mutableStateOf(false) }
    if (!typed && value != entry.text) entry = TextFieldValue(value, TextRange(value.length))
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 24.dp, bottomEnd = 8.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tintedCard(c.violet, 0.3f, c.bg2, 1f))
            .border(1.dp, c.violetLine, shape)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(prefix, style = FloveTheme.type.cardTitle, color = c.violetText)
        BasicTextField(
            entry,
            { new ->
                // a long paste is cut, not thrown away
                val text = new.text.take(max)
                val changed = text != entry.text
                entry = if (text == new.text) new else TextFieldValue(text, TextRange(text.length))
                if (changed) {
                    typed = true
                    onChange(text)
                }
            },
            Modifier.fillMaxWidth().semantics { contentDescription = prefix },
            textStyle = FloveTheme.type.cardTitle.copy(color = c.text),
            cursorBrush = SolidColor(c.violet2),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
            decorationBox = { field ->
                Box(Modifier.fillMaxWidth().heightIn(min = 72.dp)) {
                    if (entry.text.isEmpty()) Text(placeholder, style = FloveTheme.type.body, color = c.text2)
                    field()
                }
            },
        )
        Text(
            stringResource(R.string.char_counter, entry.text.length, max),
            Modifier.align(Alignment.End).clearAndSetSemantics {},
            style = FloveTheme.type.caption,
            color = if (entry.text.length >= max) c.amber else c.text2,
        )
    }
}

/** One day of the experiment's week. */
@Immutable
data class WeekDot(
    val label: String,
    val today: Boolean = false,
    val past: Boolean = false,
)

/**
 * The week of one small experiment (mockup `.expcard`): what we try, the seven days with today lit, and [content] for
 * what can be done with it.
 */
@Composable
fun ExperimentCard(
    area: String,
    icon: ImageVector,
    title: String,
    note: String?,
    days: List<WeekDot>,
    weekDescription: String,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val c = FloveTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .glowSurface(
                RoundedCornerShape(FloveTheme.radii.x2l),
                c.card,
                color.copy(alpha = 0.45f),
                Glow(color.copy(alpha = 0.28f), 1f, 0f, 1.1f, 0.9f),
                Glow(c.rose.copy(alpha = 0.10f), 0f, 1f, 0.9f, 0.7f),
            ).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, Modifier.size(16.dp), tint = color)
            Text(area.uppercase(), style = FloveTheme.type.eyebrow, color = color)
        }
        Text(title, Modifier.semantics { heading() }, style = FloveTheme.type.option, color = c.text)
        if (note != null) Text(note, style = FloveTheme.type.small, color = c.text2)
        Row(
            Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = weekDescription },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            days.forEach { WeekCell(it, color, Modifier.weight(1f)) }
        }
        content()
    }
}

@Composable
private fun WeekCell(
    day: WeekDot,
    color: Color,
    modifier: Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .height(38.dp)
            .background(
                when {
                    day.today -> color.copy(alpha = 0.3f)
                    day.past -> color.copy(alpha = 0.14f)
                    else -> c.fillFaint
                },
                shape,
            ).border(if (day.today) 1.5.dp else 1.dp, if (day.today) color else c.line, shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            day.label,
            style = FloveTheme.type.mood,
            color = if (day.today || day.past) c.text else c.text2,
            maxLines = 1,
        )
    }
}
