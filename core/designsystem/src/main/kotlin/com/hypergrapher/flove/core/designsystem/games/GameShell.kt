package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.Standard
import com.hypergrapher.flove.core.designsystem.glowSurface
import com.hypergrapher.flove.core.designsystem.over
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.tintedCard
import com.hypergrapher.flove.core.model.games.GameType

/** The bar of a round: close, the type and the deck, and the comfort level (mockup `.gbar`). */
@Composable
fun GameTopBar(
    title: String,
    subtitle: String,
    closeLabel: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    comfortLabel: String? = null,
    onComfort: () -> Unit = {},
) {
    val c = FloveTheme.colors
    Row(
        modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FloveIconButton(FloveIcons.X, closeLabel, onClose)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                title,
                Modifier.semantics { heading() },
                style = FloveTheme.type.cardName,
                color = c.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = FloveTheme.type.caption,
                color = c.text3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (comfortLabel != null) {
            FloveIconButton(FloveIcons.SlidersHorizontal, comfortLabel, onComfort)
        } else {
            Box(Modifier.size(48.dp))
        }
    }
}

/** One segment per prompt; the current one fills when it opens (mockup `.segs`). */
@Composable
fun SegmentProgress(
    current: Int,
    total: Int,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
) = SegmentProgress(List(total) { it <= current }, color, description, modifier)

/** One segment per question that can be answered in any order: each fills in its own place. */
@Composable
fun SegmentProgress(
    filled: List<Boolean>,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
) {
    val animate = rememberAnimationsEnabled()
    Row(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        filled.forEach { full ->
            val fill by animateFloatAsState(
                if (full) 1f else 0f,
                tween(if (animate) SEGMENT_IN else 0, easing = Standard),
                label = "segment",
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(FloveTheme.colors.fillSoft),
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fill)
                        .clip(CircleShape)
                        .background(color),
                )
            }
        }
    }
}

private const val SEGMENT_IN = 500

/** Where the partner is while I answer. Their answers stay locked; [live] when they play right now. */
@Composable
fun PartnerPill(
    text: AnnotatedString,
    faces: CoupleFaces,
    modifier: Modifier = Modifier,
    live: Boolean = false,
    locked: Boolean = true,
) {
    val c = FloveTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(if (live) c.mint.copy(alpha = 0.06f) else c.fillFaint)
            .border(1.dp, if (live) c.mint.copy(alpha = 0.35f) else c.line, CircleShape)
            .heightIn(min = 40.dp)
            .padding(start = 7.dp, top = 7.dp, bottom = 7.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PartnerFace(faces, AvatarSize.Xs)
        Text(
            text,
            Modifier.weight(1f),
            style = FloveTheme.type.pill.copy(fontWeight = FloveTheme.type.body.fontWeight),
            color = c.text2,
            maxLines = 2,
        )
        when {
            live -> LiveDot()
            locked -> Icon(FloveIcons.Lock, null, Modifier.size(14.dp), tint = c.text3)
        }
    }
}

/** Area and depth of a prompt, in the corner of its card (mockup `.areatag`). */
@Composable
fun AreaTag(
    area: String,
    depth: Int,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    Row(
        modifier
            .background(c.fillFaint, CircleShape)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            area,
            style = FloveTheme.type.badge.copy(fontWeight = FloveTheme.type.eyebrow.fontWeight),
            color = c.text3,
            maxLines = 1,
        )
        DepthDots(depth, color)
    }
}

/** Which side of a prompt is up. A guess turns the card over to the partner's rose side. */
enum class PromptSide { Self, Guess }

/**
 * The question of a prompt (mockup `.pcard`). A new prompt slides in with a small overshoot; turning from my answer to
 * the guess flips the card in from its edge. [key] identifies the prompt.
 */
@Composable
fun PromptCard(
    type: GameType,
    side: PromptSide,
    key: Any,
    who: String,
    question: String,
    modifier: Modifier = Modifier,
    faces: CoupleFaces? = null,
    hint: String? = null,
    tag: @Composable () -> Unit = {},
) {
    val c = FloveTheme.colors
    val guess = side == PromptSide.Guess
    val color = if (guess) c.roseIcon else type.color
    val animate = rememberAnimationsEnabled()
    val progress = remember(key, side) { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(key, side) {
        if (guess) {
            progress.animateTo(1f, tween(GameMotion.CARD_FLIP_IN, easing = Standard))
        } else {
            progress.animateTo(1f, tween(GameMotion.CARD_IN, easing = GameMotion.spring))
        }
    }
    val glow =
        if (guess) {
            Glow(c.rose.copy(alpha = 0.24f), 1f, 0f, 1f, 0.8f, 0.65f)
        } else {
            Glow(color.copy(alpha = 0.22f), 0f, 0f, 1f, 0.8f, 0.65f)
        }
    Column(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                val p = progress.value
                alpha = p.coerceIn(0f, 1f)
                if (guess) {
                    rotationY = -90f * (1f - p)
                    cameraDistance = CAMERA * density
                } else {
                    translationY = (1f - p) * 24.dp.toPx()
                    scaleX = 0.96f + 0.04f * p
                    scaleY = scaleX
                }
            }.heightIn(min = 150.dp)
            .glowSurface(RoundedCornerShape(FloveTheme.radii.x2l), c.card, color.copy(alpha = 0.35f), glow)
            .padding(horizontal = 20.dp, vertical = 22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (faces != null) {
                if (guess) PartnerFace(faces, AvatarSize.Xs) else MyFace(faces, AvatarSize.Xs)
            }
            Text(who.uppercase(), Modifier.weight(1f), style = FloveTheme.type.eyebrow, color = color, maxLines = 2)
            tag()
        }
        Text(
            question,
            Modifier.padding(top = 12.dp).semantics { heading() },
            style = FloveTheme.type.prompt,
            color = c.text,
        )
        if (hint != null) {
            Text(hint, Modifier.padding(top = 10.dp), style = FloveTheme.type.caption, color = c.text3)
        }
    }
}

internal const val CAMERA = 12f

/** Three rungs of a Deep Talk round with the current one lit (mockup `.ladder`). [current] counts from 0. */
@Composable
fun RungLadder(
    rungs: List<String>,
    current: Int,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.tile)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        rungs.forEachIndexed { i, rung ->
            val on = i == current
            val fill = if (on) tintedCard(c.rose, 0.3f, c.card, 1f) else tintedCard(c.fillFaint, 0.06f, c.bg2)
            Text(
                rung,
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(fill)
                    .border(1.dp, if (i <= current) c.roseLine else c.line, shape)
                    .padding(horizontal = 4.dp, vertical = 9.dp),
                style = FloveTheme.type.mood.copy(fontWeight = FloveTheme.type.badge.fontWeight),
                color =
                    when {
                        on -> c.text
                        i < current -> c.roseText
                        else -> c.text3
                    },
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
