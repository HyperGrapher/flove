package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.GradientText
import com.hypergrapher.flove.core.designsystem.cardClick
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.glowSurface
import com.hypergrapher.flove.core.designsystem.mix
import com.hypergrapher.flove.core.designsystem.onVisible
import com.hypergrapher.flove.core.designsystem.over
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled

/** Runs from 0 to 1 once, the first time the element is on screen. Charts below the fold wait for their moment. */
@Composable
internal fun rememberDraw(
    visible: Boolean,
    durationMillis: Int = GameMotion.BAR,
    delayMillis: Int = 0,
    easing: Easing = GameMotion.easeOut,
): () -> Float {
    val animate = rememberAnimationsEnabled()
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(visible) {
        if (visible) progress.animateTo(1f, tween(durationMillis, delayMillis, easing))
    }
    return { progress.value }
}

/** Something new about the partner (mockup `.lc`): "Now you know" cards in a sideways rail. */
@Composable
fun LearnedCard(
    label: String,
    text: String,
    modifier: Modifier = Modifier,
    index: Int = 0,
    accent: Color = FloveTheme.colors.violet2,
    icon: ImageVector = FloveIcons.Sparkles,
    onClick: (() -> Unit)? = null,
    /** The question, when [label] does not say it. */
    note: String? = null,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    Column(
        modifier
            .cardIn(index)
            .then(if (onClick != null) Modifier.cardClick(onClick) else Modifier)
            .width(200.dp)
            .heightIn(min = 118.dp)
            .glowSurface(
                shape,
                c.card,
                accent.copy(alpha = 0.38f),
                Glow(accent.copy(alpha = 0.22f), 0f, 0f, 1.1f, 0.9f),
            ).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.size(26.dp).background(accent.copy(alpha = 0.2f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, Modifier.size(14.dp), tint = accent) }
            Text(label, style = FloveTheme.type.mood, color = accent, maxLines = 2)
        }
        Text(text, Modifier.padding(top = 10.dp), style = FloveTheme.type.label, color = c.text)
        if (note != null) {
            Text(note, Modifier.padding(top = 4.dp), style = FloveTheme.type.caption, color = c.text2)
        }
    }
}

/** How often we were in sync in one area: a bar of small steps, one per answer, so few prompts don't look exact. */
@Composable
fun AreaSyncBar(
    label: String,
    value: String,
    hits: Int,
    total: Int,
    color: Color,
    modifier: Modifier = Modifier,
    index: Int = 0,
) {
    val c = FloveTheme.colors
    var visible by remember { mutableStateOf(false) }
    val draw = rememberDraw(visible, delayMillis = index * GameMotion.CARD_STAGGER * 2)
    val end = color.mix(0.35f, c.rose)
    Column(modifier.fillMaxWidth().onVisible { visible = it }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = FloveTheme.type.chip, color = c.text)
            Text(value, style = FloveTheme.type.chip, color = c.text2)
        }
        Canvas(Modifier.fillMaxWidth().padding(top = 6.dp).height(10.dp)) {
            val steps = total.coerceAtLeast(1)
            val gap = 4.dp.toPx()
            val width = (size.width - gap * (steps - 1)) / steps
            val round = CornerRadius(size.height / 2)
            val brush = Brush.horizontalGradient(listOf(color, end), 0f, size.width)
            repeat(steps) { i ->
                val left = i * (width + gap)
                drawRoundRect(Color.White.copy(alpha = 0.07f), Offset(left, 0f), Size(width, size.height), round)
                val fill = (draw() * hits - i).coerceIn(0f, 1f)
                if (fill > 0f) {
                    clipRect(right = left + width * fill) {
                        drawRoundRect(brush, Offset(left, 0f), Size(width, size.height), round)
                    }
                }
            }
        }
    }
}

/** A tiny debate: my pick from the left, the partner's from the right, meeting in the middle (mockup `.split`). */
@Composable
fun DebateRow(
    mine: String,
    partner: String,
    myIcon: ImageVector,
    partnerIcon: ImageVector,
    faces: CoupleFaces,
    modifier: Modifier = Modifier,
    index: Int = 0,
) {
    val c = FloveTheme.colors
    var visible by remember { mutableStateOf(false) }
    val draw = rememberDraw(visible, delayMillis = index * GameMotion.CARD_STAGGER * 2)
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .fillMaxWidth()
            .onVisible { visible = it }
            .clip(shape)
            .background(c.card)
            .drawBehind {
                val half = size.width / 2 * draw()
                val skew = 10.dp.toPx()
                val left =
                    Path().apply {
                        moveTo(0f, 0f)
                        lineTo(half + skew, 0f)
                        lineTo(half - skew, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                val right =
                    Path().apply {
                        moveTo(size.width, 0f)
                        lineTo(size.width - half + skew, 0f)
                        lineTo(size.width - half - skew, size.height)
                        lineTo(size.width, size.height)
                        close()
                    }
                drawPath(
                    left,
                    Brush.horizontalGradient(listOf(c.violet.copy(alpha = 0.36f), c.violet.copy(alpha = 0.14f))),
                )
                drawPath(
                    right,
                    Brush.horizontalGradient(listOf(c.rose.copy(alpha = 0.14f), c.rose.copy(alpha = 0.36f))),
                )
            }.border(1.dp, c.line, shape)
            .heightIn(min = 52.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MyFace(faces, AvatarSize.Xs)
        Text(
            mine,
            Modifier.weight(1f).padding(start = 8.dp, end = 4.dp),
            style = FloveTheme.type.pill,
            color = c.violetText,
        )
        Icon(myIcon, null, Modifier.size(15.dp), tint = c.violet2)
        Box(Modifier.width(26.dp))
        Icon(partnerIcon, null, Modifier.size(15.dp), tint = c.roseIcon)
        Text(
            partner,
            Modifier.weight(1f).padding(start = 4.dp, end = 8.dp),
            style = FloveTheme.type.pill,
            color = c.roseText,
            textAlign = TextAlign.End,
        )
        PartnerFace(faces, AvatarSize.Xs)
    }
}

/** Something we share, as a chip with both of us on it (mockup `.tchip`). */
@Composable
fun SharedChip(
    text: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    accent: Color = FloveTheme.colors.rose,
    index: Int = 0,
    leading: (@Composable () -> Unit)? = null,
) {
    val c = FloveTheme.colors
    Row(
        modifier
            .cardIn(index)
            .background(accent.copy(alpha = 0.12f).over(c.card), CircleShape)
            .border(1.dp, accent.copy(alpha = 0.32f), CircleShape)
            .padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (leading != null) leading() else Icon(icon, null, Modifier.size(16.dp), tint = accent)
        Text(text, style = FloveTheme.type.chip, color = c.text)
    }
}

/** Both faces side by side, small. */
@Composable
fun BothFaces(
    faces: CoupleFaces,
    modifier: Modifier = Modifier,
    size: AvatarSize = AvatarSize.Xs,
) = Row(modifier) {
    MyFace(faces, size)
    PartnerFace(faces, size, Modifier.offset(x = -(size.size / 3)))
}

/** One number of "Your story so far". */
@androidx.compose.runtime.Immutable
data class StoryNumber(
    val value: String,
    val label: String,
)

/**
 * Your story so far (mockup `.story`): three numbers and how in sync the last rounds were, as a soft curve with a glow
 * under it and the newest round marked. [points] are 0..1, oldest first; fewer than two hide the curve.
 */
@Composable
fun StoryCard(
    numbers: List<StoryNumber>,
    points: List<Float>,
    startLabel: String,
    endLabel: String,
    chartDescription: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.panel)
    Column(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.cardClick(onClick) else Modifier)
            .glowSurface(
                shape,
                c.card,
                c.violetLine,
                Glow(c.violet.copy(alpha = 0.24f), 1f, 0f, 1f, 0.8f, 0.6f),
                Glow(c.rose.copy(alpha = 0.10f), 0f, 1f, 0.8f, 0.7f),
            ).padding(18.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            numbers.forEachIndexed { i, number ->
                Column(Modifier.weight(1f)) {
                    val style = FloveTheme.type.numberSmall
                    if (i ==
                        1
                    ) {
                        GradientText(number.value, style = style)
                    } else {
                        Text(number.value, style = style, color = c.text)
                    }
                    Text(number.label, Modifier.padding(top = 2.dp), style = FloveTheme.type.mood, color = c.text2)
                }
            }
        }
        if (points.size > 1) {
            SyncCurve(points, chartDescription, Modifier.padding(top = 14.dp))
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(startLabel, style = FloveTheme.type.mood, color = c.text2)
                Text(endLabel, style = FloveTheme.type.mood, color = c.text2)
            }
        }
    }
}

/** The curve of [StoryCard]; it draws itself once when it comes on screen. */
@Composable
fun SyncCurve(
    points: List<Float>,
    description: String,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    var visible by remember { mutableStateOf(false) }
    val draw = rememberDraw(visible, GameMotion.RING)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(72.dp)
            .onVisible { visible = it }
            .clearAndSetSemantics { contentDescription = description },
    ) {
        val inset = 6.dp.toPx()
        val w = size.width - inset * 2
        val h = size.height - inset * 2
        val dots =
            points.mapIndexed { i, v ->
                Offset(inset + w * i / (points.size - 1), inset + h * (1f - v.coerceIn(0f, 1f)))
            }
        listOf(0f, 0.5f, 1f).forEach {
            val y = inset + h * it
            drawLine(Color.White.copy(alpha = 0.05f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
        val line =
            Path().apply {
                moveTo(dots.first().x, dots.first().y)
                dots.zipWithNext { a, b ->
                    val mid = (a.x + b.x) / 2
                    cubicTo(mid, a.y, mid, b.y, b.x, b.y)
                }
            }
        val area =
            Path().apply {
                addPath(line)
                lineTo(dots.last().x, size.height)
                lineTo(dots.first().x, size.height)
                close()
            }
        val brush = Brush.horizontalGradient(listOf(c.violet2, c.rose), 0f, size.width)
        clipRect(right = inset + (w + inset) * draw()) {
            drawPath(area, Brush.verticalGradient(listOf(c.violet.copy(alpha = 0.32f), c.violet.copy(alpha = 0f))))
            drawPath(line, brush, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            dots.dropLast(1).forEach {
                drawCircle(c.card, 3.dp.toPx(), it)
                drawCircle(c.violet2, 2.dp.toPx(), it)
            }
        }
        val last = dots.last()
        val pop = ((draw() - 0.85f) / 0.15f).coerceIn(0f, 1f)
        if (pop > 0f) {
            drawCircle(c.rose.copy(alpha = 0.25f * pop), 10.dp.toPx() * pop, last)
            drawCircle(Color.White, 5.dp.toPx() * pop, last)
            drawCircle(c.rose, 3.5.dp.toPx() * pop, last)
        }
    }
}

/** One small step per prompt, lit where we were in sync (mockup `.mini`). */
@Composable
fun MiniStrip(
    matched: List<Boolean?>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        matched.forEach {
            Box(
                Modifier
                    .size(10.dp, 6.dp)
                    .background(if (it == true) color else Color.White.copy(alpha = 0.1f), RoundedCornerShape(2.dp)),
            )
        }
    }
}
