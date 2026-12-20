package com.hypergrapher.flove.core.designsystem

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.model.rituals.MoodKeys

/** Question option: at least 54 dp, radio at the left, selected = violet border and violet 16% fill. */
@Composable
fun OptionRow(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.lg)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 54.dp)
                .clip(shape)
                .background(if (selected) c.violetSoft else c.card)
                .border(1.dp, if (selected) c.violet2 else c.line, shape)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = FloveTheme.spacing.s4, vertical = FloveTheme.spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        Box(
            modifier = Modifier.size(22.dp).border(2.dp, if (selected) c.violet2 else c.line2, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(10.dp).background(c.violet2, CircleShape))
        }
        Text(text, style = FloveTheme.type.label, color = c.text, modifier = Modifier.weight(1f))
    }
}

/** The 12 moods of the "Tonight" check-in. */
enum class Mood(
    val icon: ImageVector,
    @StringRes val label: Int,
    /** "%1$s is feeling tired": the sentence for a partner's feeling, with the name as the argument. */
    @StringRes val sentence: Int,
) {
    Happy(FloveIcons.Smile, R.string.mood_happy, R.string.feeling_sentence_happy),
    Sad(FloveIcons.Frown, R.string.mood_sad, R.string.feeling_sentence_sad),
    Stressed(FloveIcons.CloudLightning, R.string.mood_stressed, R.string.feeling_sentence_stressed),
    Tired(FloveIcons.Moon, R.string.mood_tired, R.string.feeling_sentence_tired),
    Excited(FloveIcons.Sparkles, R.string.mood_excited, R.string.feeling_sentence_excited),
    Calm(FloveIcons.Leaf, R.string.mood_calm, R.string.feeling_sentence_calm),
    Anxious(FloveIcons.Activity, R.string.mood_anxious, R.string.feeling_sentence_anxious),
    Loved(FloveIcons.Heart, R.string.mood_loved, R.string.feeling_sentence_loved),
    MissYou(FloveIcons.HeartCrack, R.string.mood_miss_you, R.string.feeling_sentence_miss_you),
    CantSleep(FloveIcons.Bed, R.string.mood_cant_sleep, R.string.feeling_sentence_cant_sleep),
    BadDay(FloveIcons.CloudRain, R.string.mood_bad_day, R.string.feeling_sentence_bad_day),
    NeedBoost(FloveIcons.Zap, R.string.mood_need_boost, R.string.feeling_sentence_need_boost),
}

/** The mood a stored key names; the keys are the server's (`miss_you`), the enum names are Kotlin's. */
fun moodOfKey(key: String?): Mood? = key?.let { k -> Mood.entries.firstOrNull { MoodKeys.fromEnumName(it.name) == k } }

private const val MOOD_COLUMNS = 4

/** 4-column grid of the 12 moods; the selected one lifts 2 dp and glows violet. */
@Composable
fun MoodGrid(
    selected: Mood?,
    onSelect: (Mood) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        Mood.entries.chunked(MOOD_COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
                row.forEach { mood ->
                    MoodTile(mood, mood == selected, { onSelect(mood) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MoodTile(
    mood: Mood,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.lg)
    val lift = animateDpAsState(if (selected) (-2).dp else 0.dp, tween(FloveMotion.FAST), label = "moodLift")
    Column(
        modifier =
            modifier
                .offset(y = lift.value)
                .then(if (selected) Modifier.floveGlow(c.violet, shape, alpha = 0.35f) else Modifier)
                .clip(shape)
                .background(if (selected) c.violetSoft else c.card)
                .border(1.dp, if (selected) c.violet2 else c.line, shape)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .defaultMinSize(minHeight = 72.dp)
                .padding(horizontal = 2.dp, vertical = FloveTheme.spacing.s2),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(mood.icon, null, Modifier.size(24.dp), tint = if (selected) c.violet2 else c.text2)
        Text(
            text = stringResource(mood.label),
            style = FloveTheme.type.mood.copy(textAlign = TextAlign.Center),
            color = if (selected) c.text else c.text2,
            maxLines = 2,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** The word shown under the hearts for a rating of 1 to 5 (0 = none yet). */
@StringRes
fun ratingWord(rating: Int): Int? =
    when (rating) {
        1 -> R.string.rating_1
        2 -> R.string.rating_2
        3 -> R.string.rating_3
        4 -> R.string.rating_4
        5 -> R.string.rating_5
        else -> null
    }

/** Five hearts, 52 dp squares, filled up to the rating, with a word under them so the number means something. */
@Composable
fun HeartRating(
    rating: Int,
    onRatingChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
            for (n in 1..HEART_COUNT) {
                val on = n <= rating
                val description = stringResource(R.string.rating_heart, n)
                Box(
                    modifier =
                        Modifier
                            .size(52.dp)
                            .selectable(
                                selected = n == rating,
                                role = Role.RadioButton,
                                onClick = { onRatingChange(n) },
                            ).semantics { contentDescription = description },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (on) FloveIcons.HeartFilled else FloveIcons.Heart,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = if (on) c.rose else c.text3,
                    )
                }
            }
        }
        val word = ratingWord(rating)
        Text(
            text = if (word != null) stringResource(word) else "",
            style = FloveTheme.type.small,
            color = c.text2,
            modifier = Modifier.height(20.dp).padding(top = FloveTheme.spacing.s1),
        )
    }
}

private const val HEART_COUNT = 5

/** The same five hearts, read only: the partner's rating once it is revealed. */
@Composable
fun HeartRow(
    rating: Int,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
        for (n in 1..HEART_COUNT) {
            val on = n <= rating
            Icon(
                imageVector = if (on) FloveIcons.HeartFilled else FloveIcons.Heart,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = if (on) c.rose else c.text3,
            )
        }
    }
}

/** 50 x 30 switch, rose when on. */
@Composable
fun FloveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = FloveTheme.colors
    val track = animateColorAsState(if (checked) c.rose else c.line2, tween(FloveMotion.MEDIUM), label = "switchTrack")
    val thumb = animateDpAsState(if (checked) 23.dp else 3.dp, tween(FloveMotion.MEDIUM), label = "switchThumb")
    Box(
        modifier =
            modifier
                .size(50.dp, 30.dp)
                .clip(CircleShape)
                .background(track.value)
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onValueChange = onCheckedChange,
                ),
    ) {
        Box(
            Modifier
                .offset(x = thumb.value, y = 3.dp)
                .size(24.dp)
                .background(Color.White, CircleShape),
        )
    }
}

/** Pill with 36 dp segments; the selected one is filled. */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    Row(
        modifier =
            modifier
                .clip(CircleShape)
                .background(c.fillFaint)
                .border(1.dp, c.line, CircleShape)
                .padding(4.dp),
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(if (selected) c.text else Color.Transparent)
                        .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) })
                        .padding(horizontal = FloveTheme.spacing.s3),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = FloveTheme.type.small.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                    color = if (selected) c.bg else c.text2,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 18 dp checkbox, violet when checked (the tile grids of filter sheets). */
@Composable
fun FloveCheckbox(
    checked: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier
            .size(18.dp)
            .background(if (checked) c.violet else Color.Transparent, shape)
            .border(2.dp, if (checked) c.violet else c.text3, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(FloveIcons.Check, null, Modifier.size(12.dp), tint = c.onAccent)
    }
}

/**
 * A 50 dp multi-select tile: a compact colour [IconTile], the [label] and a checkbox; violet when [selected]
 * (the feed's "Filter the feed" sheet, docs/mockups/08-feed.html).
 */
@Composable
fun SelectTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.lg)
    Row(
        modifier
            .heightIn(min = 50.dp)
            .background(if (selected) c.violetSoft else c.fillFaint, shape)
            .border(1.dp, if (selected) c.violet else c.line, shape)
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
            .padding(horizontal = FloveTheme.spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        IconTile(icon, tint = tint, compact = true)
        Text(
            label,
            // two lines with hyphenation: "Stimmungen" must not be cut on a 360 dp German screen
            style =
                FloveTheme.type.small.copy(
                    fontWeight = FontWeight.SemiBold,
                    hyphens = androidx.compose.ui.text.style.Hyphens.Auto,
                    lineBreak = androidx.compose.ui.text.style.LineBreak.Paragraph,
                ),
            color = if (selected) c.text else c.text2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(vertical = FloveTheme.spacing.s2),
        )
        FloveCheckbox(selected)
    }
}
