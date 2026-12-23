package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.HeartFilled
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.floveGlow
import com.hypergrapher.flove.core.designsystem.over
import com.hypergrapher.flove.core.designsystem.pressScale
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.tintedCard

private const val SELECTED_SCALE = 1.03f
private const val UNPICKED_SCALE = 0.96f
private const val UNPICKED_ALPHA = 0.38f

/** One answer: [key] is what the server stores, [icon] a picture for it. */
@androidx.compose.runtime.Immutable
data class GameOption(
    val key: String,
    val text: String,
    val icon: ImageVector,
)

@Composable
internal fun springTo(
    value: Float,
    label: String,
) = animateFloatAsState(
    value,
    tween(if (rememberAnimationsEnabled()) FloveMotion.MEDIUM else 0, easing = GameMotion.spring),
    label = label,
)

@Composable
internal fun Modifier.option(
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return pressScale(interaction).selectable(
        selected = selected,
        interactionSource = interaction,
        indication = null,
        enabled = enabled,
        role = Role.RadioButton,
        onClick = onClick,
    )
}

/** Up to four answers as tiles in two columns (mockup `.picks`). The picked one lifts, glows and gets a check. */
@Composable
fun ChoiceTiles(
    options: List<GameOption>,
    selected: String?,
    onSelect: (String) -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Tiles slide in again for each new prompt side. */
    enterKey: Any? = Unit,
) {
    Column(modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.chunked(2).forEachIndexed { row, pair ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEachIndexed { column, option ->
                    ChoiceTile(
                        option,
                        option.key == selected,
                        { onSelect(option.key) },
                        color,
                        enabled,
                        Modifier.weight(1f).fillMaxHeight().cardIn(row * 2 + column, enterKey),
                    )
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ChoiceTile(
    option: GameOption,
    selected: Boolean,
    onClick: () -> Unit,
    color: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.card)
    val scale by springTo(if (selected) SELECTED_SCALE else 1f, "tile")
    val border by animateColorAsState(if (selected) color else c.line2, label = "tileBorder")
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }.then(if (selected) Modifier.floveGlow(color, shape, 26.dp, 0.5f) else Modifier)
            .option(selected, enabled, onClick)
            .heightIn(min = 112.dp)
            .clip(shape)
            .background(if (selected) tintedCard(color, 0.26f, c.card) else tintedCard(color, 0.04f, c.card))
            .border(1.dp, border, shape)
            .padding(12.dp),
    ) {
        Box(
            Modifier
                .size(36.dp)
                .background(color.copy(alpha = if (selected) 0.22f else 0.12f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(option.icon, null, Modifier.size(18.dp), tint = color) }
        Text(
            option.text,
            Modifier.align(Alignment.BottomStart).padding(top = 44.dp, start = 2.dp),
            style = FloveTheme.type.label.copy(fontWeight = FloveTheme.type.section.fontWeight),
            color = c.text,
        )
        CheckMark(selected, color, Modifier.align(Alignment.TopEnd))
    }
}

/** The round check that pops in on a picked tile. */
@Composable
private fun CheckMark(
    shown: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val pop by springTo(if (shown) 1f else 0f, "check")
    Box(
        modifier
            .graphicsLayer {
                scaleX = pop
                scaleY = pop
                alpha = pop.coerceIn(0f, 1f)
            }.size(22.dp)
            .background(color, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(FloveIcons.Check, null, Modifier.size(14.dp), tint = GameColors.ink) }
}

/** One to five hearts: all hearts up to the picked one fill (mockup `.hscale`). [description] names a step aloud. */
@Composable
fun ScaleHearts(
    value: Int?,
    onSelect: (Int) -> Unit,
    lowLabel: String,
    highLabel: String,
    description: (Int) -> String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    steps: Int = 5,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (step in 1..steps) {
                val filled = value != null && step <= value
                val picked = step == value
                val lift by springTo(
                    when {
                        picked -> 1f
                        filled -> 0.5f
                        else -> 0f
                    },
                    "heart",
                )
                Box(
                    Modifier
                        .weight(1f)
                        .graphicsLayer { translationY = -6.dp.toPx() * lift }
                        .option(picked, enabled) { onSelect(step) }
                        .semantics { contentDescription = description(step) }
                        .height(64.dp)
                        .clip(shape)
                        .background(if (filled) c.roseSoft else c.fillFaint)
                        .border(1.dp, if (filled) c.roseLine else c.line2, shape),
                    contentAlignment = Alignment.Center,
                ) {
                    // The hearts grow a little from step to step, so the scale reads without its labels.
                    Icon(
                        if (filled) FloveIcons.HeartFilled else FloveIcons.Heart,
                        null,
                        Modifier.size((18 + 2 * step).dp),
                        tint = if (filled) c.rose else c.text3,
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 8.dp)) {
            Text(lowLabel, Modifier.weight(1f), style = FloveTheme.type.caption, color = c.text3)
            Text(
                highLabel,
                Modifier.weight(1f),
                style = FloveTheme.type.caption,
                color = c.text3,
                textAlign = TextAlign.End,
            )
        }
    }
}

/**
 * Two big answers with "or" between them (mockup `.tot`). One tap picks; the other steps back. [timer] is the live
 * ring; [marks] draws who picked what once both picks are known (live).
 */
@Composable
fun TwoWayPick(
    first: GameOption,
    second: GameOption,
    selected: String?,
    onSelect: (String) -> Unit,
    orLabel: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    enterKey: Any? = Unit,
    timer: (@Composable () -> Unit)? = null,
    marks: @Composable (String) -> Unit = {},
) {
    val c = FloveTheme.colors
    val height = if (com.hypergrapher.flove.core.designsystem.LocalWindowClass.current.compact) 132.dp else 158.dp
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BigPick(
                first,
                selected,
                onSelect,
                c.amber,
                160f,
                enabled,
                marks,
                Modifier.heightIn(min = height).cardIn(0, enterKey),
            )
            BigPick(
                second,
                selected,
                onSelect,
                c.rose,
                200f,
                enabled,
                marks,
                Modifier.heightIn(min = height).cardIn(1, enterKey),
            )
        }
        Box(
            Modifier.size(46.dp).background(c.bg, CircleShape).border(1.dp, c.line2, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                orLabel,
                style = FloveTheme.type.small.copy(fontWeight = FloveTheme.type.title.fontWeight),
                color = c.text2,
            )
        }
        if (timer != null) Box(Modifier.align(Alignment.TopEnd).padding(12.dp)) { timer() }
    }
}

@Composable
private fun BigPick(
    option: GameOption,
    selected: String?,
    onSelect: (String) -> Unit,
    color: Color,
    degrees: Float,
    enabled: Boolean,
    marks: @Composable (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val on = selected == option.key
    val off = selected != null && !on
    val shape = RoundedCornerShape(FloveTheme.radii.panel)
    val scale by springTo(
        when {
            on -> SELECTED_SCALE
            off -> UNPICKED_SCALE
            else -> 1f
        },
        "pick",
    )
    val fade by springTo(if (off) UNPICKED_ALPHA else 1f, "fade")
    val text = if (color == c.rose) c.roseIcon else color
    Box(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = fade.coerceIn(0f, 1f)
            }.then(if (on) Modifier.floveGlow(color, shape, 30.dp, 0.5f) else Modifier)
            .option(on, enabled) { onSelect(option.key) }
            .clip(shape)
            .background(tintedCard(color, if (on) 0.34f else 0.16f, c.card, degrees = degrees))
            .border(1.dp, if (on) color else c.line2, shape),
        contentAlignment = Alignment.Center,
    ) {
        // The answer's icon again, large and faint, gives each half its own scene.
        Icon(
            option.icon,
            null,
            Modifier.align(Alignment.CenterEnd).offset(x = 22.dp, y = 14.dp).size(120.dp).graphicsLayer {
                rotationZ =
                    -12f
            },
            tint = text.copy(alpha = 0.07f),
        )
        Column(
            Modifier.padding(horizontal = 40.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(48.dp).background(color.copy(alpha = 0.16f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(option.icon, null, Modifier.size(24.dp), tint = text) }
            Text(option.text, style = FloveTheme.type.option, color = c.text, textAlign = TextAlign.Center)
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)) { marks(option.key) }
    }
}

/** What a pair said together, over the two tiles: "Same pick!" or "Tiny debate!" (mockup `.flash`). */
@Composable
fun BoxScope.FlashPill(
    text: String?,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shown by springTo(if (text != null) 1f else 0f, "flash")
    val last = remember(text) { text } ?: return
    Text(
        last,
        modifier
            .align(Alignment.Center)
            .graphicsLayer {
                val s = 0.6f + 0.4f * shown
                scaleX = s
                scaleY = s
                alpha = shown.coerceIn(0f, 1f)
            }.background(c.bg.copy(alpha = 0.9f), CircleShape)
            .border(1.dp, c.line2, CircleShape)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        style = FloveTheme.type.section.copy(fontWeight = FloveTheme.type.title.fontWeight),
        color = c.text,
    )
}

/** Me, the partner, or both of us (mockup `.whos`). Keys are `me`, `partner` and `both`. */
@Composable
fun WhoPicker(
    faces: CoupleFaces,
    meLabel: String,
    partnerLabel: String,
    bothLabel: String,
    selected: String?,
    onSelect: (String) -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    enterKey: Any? = Unit,
) {
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Max).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        listOf(WHO_ME to meLabel, WHO_PARTNER to partnerLabel, WHO_BOTH to bothLabel).forEachIndexed {
            i,
            (key, label),
            ->
            WhoTile(
                label,
                key == selected,
                { onSelect(key) },
                color,
                enabled,
                Modifier.weight(1f).fillMaxHeight().cardIn(i, enterKey),
            ) {
                when (key) {
                    WHO_ME -> {
                        MyFace(faces, AvatarSize.Lg)
                    }

                    WHO_PARTNER -> {
                        PartnerFace(faces, AvatarSize.Lg)
                    }

                    else -> {
                        Row(Modifier.padding(start = 12.dp)) {
                            MyFace(faces, AvatarSize.Md)
                            PartnerFace(faces, AvatarSize.Md, Modifier.offset(x = (-12).dp))
                        }
                    }
                }
            }
        }
    }
}

const val WHO_ME = "me"
const val WHO_PARTNER = "partner"
const val WHO_BOTH = "both"

@Composable
private fun WhoTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    color: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    face: @Composable () -> Unit,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.card)
    val lift by springTo(if (selected) 1f else 0f, "who")
    Column(
        modifier
            .graphicsLayer { translationY = -4.dp.toPx() * lift }
            .then(if (selected) Modifier.floveGlow(color, shape, 24.dp, 0.45f) else Modifier)
            .option(selected, enabled, onClick)
            .clip(shape)
            .background(tintedCard(color, if (selected) 0.24f else 0.04f, c.card, degrees = 170f))
            .border(1.dp, if (selected) color else c.line2, shape)
            .padding(start = 6.dp, end = 6.dp, top = 18.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.height(58.dp).graphicsLayer {
                val s = 1f + 0.1f * lift
                scaleX = s
                scaleY = s
                rotationZ = -6f * lift
            },
            contentAlignment = Alignment.Center,
        ) { face() }
        Text(
            label,
            style = FloveTheme.type.label.copy(fontWeight = FloveTheme.type.title.fontWeight),
            color = c.text,
            textAlign = TextAlign.Center,
        )
    }
}
