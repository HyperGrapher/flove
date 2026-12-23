package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveColors
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.R
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.floveGlow
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.designsystem.onVisible
import com.hypergrapher.flove.core.designsystem.over
import com.hypergrapher.flove.core.designsystem.pressScale
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.tintedCard
import com.hypergrapher.flove.core.model.games.GameType
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

// Same Page: where each of us stands between two ends, and the three things that matter most.

/** From the mockup: my dot lands in 900 ms, the partner's follows 300 ms later. */
private const val DOT_LAND = 900
private const val DOT_FOLLOW = 300
private const val STEPS = 5
const val TOP_PICKS = 3

private fun fraction(
    step: Int,
    steps: Int,
) = (step - 1f) / (steps - 1)

/** The step under [x] on a line [width] wide. */
internal fun stepAt(
    x: Float,
    width: Float,
    steps: Int,
): Int = ((x / width.coerceAtLeast(1f)).coerceIn(0f, 1f) * (steps - 1)).roundToInt() + 1

/**
 * Place yourself between two ends (mockup `.sliderc`): drag or tap, and the knob snaps to one of [steps] places with a
 * tick of the phone. Until I touched it, the knob is hollow in the middle, so nothing is answered by accident.
 */
@Composable
fun LineSlider(
    value: Int?,
    onSelect: (Int) -> Unit,
    low: String,
    high: String,
    hint: String,
    label: String,
    description: (Int) -> String,
    modifier: Modifier = Modifier,
    steps: Int = STEPS,
) {
    val c = FloveTheme.colors
    val haptics = LocalHapticFeedback.current
    var drag by remember { mutableStateOf<Float?>(null) }
    var width by remember { mutableFloatStateOf(1f) }
    val rest = value?.let { fraction(it, steps) } ?: 0.5f
    val animate = rememberAnimationsEnabled()
    val settled by animateFloatAsState(
        rest,
        tween(if (animate) FloveMotion.MEDIUM else 0, easing = GameMotion.spring),
        label = "knob",
    )
    val current by rememberUpdatedState(value)
    val select by rememberUpdatedState(onSelect)

    fun choose(x: Float) {
        val step = stepAt(x, width, steps)
        if (step != current) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            select(step)
        }
    }
    LineCard(modifier) {
        Ends(low, high)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .semantics {
                    contentDescription = label
                    stateDescription = value?.let(description) ?: hint
                    progressBarRangeInfo =
                        ProgressBarRangeInfo((value ?: ((steps + 1) / 2)).toFloat(), 1f..steps.toFloat(), steps - 2)
                    setProgress { target ->
                        select(target.roundToInt().coerceIn(1, steps))
                        true
                    }
                }.onSizeChanged { width = it.width.toFloat() }
                .pointerInput(steps) { detectTapGestures { choose(it.x) } }
                .pointerInput(steps) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            drag = it.x
                            choose(it.x)
                        },
                        onDragEnd = { drag = null },
                        onDragCancel = { drag = null },
                    ) { change, _ ->
                        change.consume()
                        drag = change.position.x
                        choose(change.position.x)
                    }
                },
        ) {
            line(c, size.height / 2, steps)
            val at = drag?.let { (it / size.width).coerceIn(0f, 1f) } ?: settled
            knob(Offset(knobX(at), size.height / 2), c.violet, filled = value != null, held = drag != null)
        }
        Text(
            value?.let(description) ?: hint,
            Modifier.fillMaxWidth().clearAndSetSemantics {},
            style = FloveTheme.type.small,
            color = if (value == null) c.text2 else c.violetText,
            textAlign = TextAlign.Center,
        )
    }
}

/** Dots keep their whole circle inside the canvas. */
private val DrawScope.inset get() = 12.dp.toPx()

private fun DrawScope.knobX(at: Float) = inset + (size.width - 2 * inset) * at

private fun DrawScope.line(
    c: FloveColors,
    y: Float,
    steps: Int,
) {
    val brush = Brush.horizontalGradient(listOf(c.violet, GameType.SamePage.color, c.rose), 0f, size.width)
    drawLine(brush, Offset(0f, y), Offset(size.width, y), 3.dp.toPx(), StrokeCap.Round, alpha = 0.65f)
    repeat(steps) {
        val x = knobX(it / (steps - 1f))
        drawLine(c.text3, Offset(x, y + 14.dp.toPx()), Offset(x, y + 20.dp.toPx()), 1.5.dp.toPx(), StrokeCap.Round)
    }
}

private fun DrawScope.knob(
    at: Offset,
    color: Color,
    filled: Boolean,
    held: Boolean,
) {
    val r = (if (held) 14.dp else 12.dp).toPx()
    if (filled) drawCircle(color.copy(alpha = if (held) 0.4f else 0.25f), r * 1.7f, at)
    drawCircle(GameColors.knob, r, at)
    drawCircle(if (filled) color else GameColors.ink, r - 4.dp.toPx(), at)
}

@Composable
private fun LineCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .border(1.dp, c.line2, shape)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

@Composable
private fun Ends(
    low: String,
    high: String,
) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    val style = FloveTheme.type.chip
    Text(low, Modifier.weight(1f), style = style, color = FloveTheme.colors.text)
    Text(high, Modifier.weight(1f), style = style, color = FloveTheme.colors.text, textAlign = TextAlign.End)
}

/** Both of us on one line. A missing answer (passed, deleted) has no dot. */
@Immutable
data class SharedLine(
    val label: String,
    val mine: Int?,
    val partner: Int?,
    val low: String = "",
    val high: String = "",
    /** Said aloud in place of the drawing. */
    val description: String = "",
)

/** Close enough to count as aligned (docs/design/13-explore-games.md §7.6.5). */
private fun SharedLine.isAligned() = mine != null && partner != null && abs(mine - partner) <= 1

/**
 * Our two dots on the same line (mockup `.dotline`): both start in the middle and slide to their answers, mine first,
 * then the partner's, while the stretch between them fills from its midpoint, in amber when it is worth a chat.
 * [onLanded] is called once both have arrived; [progress] pins a frame for the gallery.
 */
@Composable
fun DotLine(
    line: SharedLine,
    faces: CoupleFaces,
    modifier: Modifier = Modifier,
    steps: Int = STEPS,
    progress: Float? = null,
    onLanded: () -> Unit = {},
) {
    val c = FloveTheme.colors
    var visible by remember { mutableStateOf(false) }
    val draw = rememberDraw(visible, DOT_LAND + DOT_FOLLOW * 2, easing = LinearEasing)
    val landedNow by rememberUpdatedState(onLanded)
    LaunchedEffect(Unit) {
        snapshotFlow { draw() }.first { it >= (DOT_LAND + DOT_FOLLOW) / (DOT_LAND + DOT_FOLLOW * 2f) }
        landedNow()
    }
    Column(
        modifier
            .fillMaxWidth()
            .onVisible { visible = it }
            .clearAndSetSemantics { contentDescription = line.description },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Ends(line.low, line.high)
        Canvas(Modifier.fillMaxWidth().height(40.dp)) { dots(line, c, steps, progress ?: draw(), large = true) }
        BoxWithConstraints(Modifier.fillMaxWidth().height(24.dp)) {
            val room = maxWidth - 24.dp

            fun seen(delay: Int) = landed(progress ?: draw(), delay)
            val together = line.mine != null && line.mine == line.partner
            val shift = if (together) 9.dp else 0.dp
            line.mine?.let {
                MyFace(
                    faces,
                    AvatarSize.Xs,
                    Modifier.offset(x = room * fraction(it, steps) - shift).graphicsLayer {
                        alpha =
                            seen(0)
                    },
                )
            }
            line.partner?.let {
                PartnerFace(
                    faces,
                    AvatarSize.Xs,
                    Modifier.offset(x = room * fraction(it, steps) + shift).graphicsLayer {
                        alpha =
                            seen(DOT_FOLLOW)
                    },
                )
            }
        }
    }
}

/** How far a dot that starts [delay] ms in has landed. */
private fun landed(
    progress: Float,
    delay: Int,
) = ((progress * (DOT_LAND + DOT_FOLLOW * 2f) - delay) / DOT_LAND).coerceIn(0f, 1f)

private fun DrawScope.dots(
    line: SharedLine,
    c: FloveColors,
    steps: Int,
    progress: Float,
    large: Boolean,
) {
    val total = DOT_LAND + DOT_FOLLOW * 2f
    val y = size.height / 2
    val r = (if (large) 10.dp else 8.dp).toPx()

    val brush = Brush.horizontalGradient(listOf(c.violet, GameType.SamePage.color, c.rose), 0f, size.width)
    drawLine(brush, Offset(0f, y), Offset(size.width, y), 3.dp.toPx(), StrokeCap.Round, alpha = 0.5f)
    // both slide sideways from the middle of the line to their answers
    val middle = knobX(0.5f)

    fun slid(
        target: Float,
        delay: Int,
    ) = middle + (target - middle) * GameMotion.spring.transform(landed(progress, delay))
    val mine = line.mine?.let { knobX(fraction(it, steps)) }
    val partner = line.partner?.let { knobX(fraction(it, steps)) }
    if (mine != null && partner != null) {
        val filled = ((progress * total - DOT_LAND) / (DOT_FOLLOW * 2)).coerceIn(0f, 1f)
        val color = if (line.isAligned()) c.mint else c.amber
        val midpoint = (mine + partner) / 2
        val from = midpoint + (mine - midpoint) * filled
        val to = midpoint + (partner - midpoint) * filled
        drawLine(color, Offset(from, y), Offset(to, y), 5.dp.toPx(), StrokeCap.Round, alpha = filled)
    }
    // the same place: the two dots stand side by side, touching
    val side = if (mine != null && mine == partner) r * 0.8f else 0f
    partner?.let { dot(Offset(slid(it + side, DOT_FOLLOW), y), r, c.rose, c.card) }
    mine?.let { dot(Offset(slid(it - side, 0), y), r, c.violet, c.card) }
}

private fun DrawScope.dot(
    at: Offset,
    r: Float,
    color: Color,
    surface: Color,
) {
    drawCircle(surface, r + 2.dp.toPx(), at)
    drawCircle(color, r, at)
    drawCircle(GameColors.knob.copy(alpha = 0.85f), r * 0.32f, at)
}

/** Every slider of a round on one card (mockup `.dotmap`): the picture of a Same Page result. */
@Composable
fun DotMap(
    lines: List<SharedLine>,
    modifier: Modifier = Modifier,
    steps: Int = STEPS,
) {
    val c = FloveTheme.colors
    var visible by remember { mutableStateOf(false) }
    val draw = rememberDraw(visible, DOT_LAND + DOT_FOLLOW * 2, easing = LinearEasing)
    LineCard(modifier.onVisible { visible = it }) {
        lines.forEach { line ->
            Column(Modifier.clearAndSetSemantics { contentDescription = line.description }) {
                Text(line.label, style = FloveTheme.type.caption, color = c.text2)
                Canvas(Modifier.fillMaxWidth().height(28.dp)) { dots(line, c, steps, draw(), large = false) }
            }
        }
    }
}

/**
 * Pick my top three, in order (mockup `.ranks`). A tap gives the next number, another tap takes it back and the ones
 * after it move up. [numberLabel] says a place aloud.
 */
@Composable
fun RankTopThree(
    options: List<GameOption>,
    picked: List<String>,
    onToggle: (String) -> Unit,
    color: Color,
    numberLabel: (Int) -> String,
    modifier: Modifier = Modifier,
    enterKey: Any? = Unit,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, option ->
            val place = picked.indexOf(option.key)
            val on = place >= 0
            val full = picked.size >= TOP_PICKS && !on
            val interaction = remember { MutableInteractionSource() }
            val dim by animateFloatAsState(if (full) 0.5f else 1f, label = "rankDim")
            Row(
                Modifier
                    .fillMaxWidth()
                    .cardIn(i, enterKey)
                    .graphicsLayer { alpha = dim }
                    .pressScale(interaction)
                    .toggleable(on, interaction, null, !full, Role.Checkbox) { onToggle(option.key) }
                    .semantics { if (on) stateDescription = numberLabel(place + 1) }
                    .clip(shape)
                    .background(tintedCard(color, if (on) 0.24f else 0.04f, c.card))
                    .border(1.dp, if (on) color else c.line2, shape)
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RankNumber(place.takeIf { on }?.plus(1), color)
                Text(
                    option.text,
                    Modifier.weight(1f),
                    style = FloveTheme.type.label,
                    color = c.text,
                )
                Icon(option.icon, null, Modifier.size(20.dp), tint = if (on) color else c.text3)
            }
        }
    }
}

@Composable
private fun RankNumber(
    place: Int?,
    color: Color,
) {
    val c = FloveTheme.colors
    val pop by animateFloatAsState(
        if (place != null) 1f else 0f,
        tween(if (rememberAnimationsEnabled()) FloveMotion.MEDIUM else 0, easing = GameMotion.spring),
        label = "rank",
    )
    Box(Modifier.size(30.dp).border(1.5.dp, c.line2, CircleShape), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .graphicsLayer {
                    scaleX = pop
                    scaleY = pop
                }.size(30.dp)
                .background(color, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (place != null) {
                Text(
                    place.toString(),
                    Modifier.clearAndSetSemantics {},
                    style = FloveTheme.type.cardName,
                    color = GameColors.ink,
                )
            }
        }
    }
}

/** Our two top threes next to each other; what we share glows (mockup `.rankcmp`). */
@Composable
fun RankCompare(
    mine: List<GameOption>,
    partner: List<GameOption>,
    myLabel: String,
    partnerLabel: String,
    faces: CoupleFaces,
    modifier: Modifier = Modifier,
) {
    val shared = mine.map { it.key }.intersect(partner.map { it.key }.toSet())
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        RankColumn(mine, shared, myLabel, true, Modifier.weight(1f)) { MyFace(faces, AvatarSize.Xs) }
        RankColumn(partner, shared, partnerLabel, false, Modifier.weight(1f)) { PartnerFace(faces, AvatarSize.Xs) }
    }
}

@Composable
private fun RankColumn(
    options: List<GameOption>,
    shared: Set<String>,
    label: String,
    mine: Boolean,
    modifier: Modifier,
    face: @Composable () -> Unit,
) {
    val c = FloveTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            face()
            Text(label, style = FloveTheme.type.mood, color = c.text2)
        }
        options.forEachIndexed { i, option ->
            val hit = option.key in shared
            val color = if (hit) c.mint else c.text3
            val sharedSays = stringResource(R.string.rank_shared)
            val shape = RoundedCornerShape(14.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .cardIn(i * 2 + if (mine) 2 else 3)
                    .then(if (hit) Modifier.floveGlow(c.mint, shape, 16.dp, 0.28f) else Modifier)
                    .clip(shape)
                    .background(if (hit) c.mint.copy(alpha = 0.16f).over(c.card) else c.surface)
                    .border(1.dp, if (hit) c.mint.copy(alpha = 0.5f) else c.line, shape)
                    .heightIn(min = 48.dp)
                    .semantics(mergeDescendants = true) { if (hit) stateDescription = sharedSays }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text((i + 1).toString(), style = FloveTheme.type.cardName, color = color)
                Text(option.text, Modifier.weight(1f), style = FloveTheme.type.pill, color = c.text)
                // not by colour alone (L13)
                if (hit) Icon(FloveIcons.Check, null, Modifier.size(14.dp), tint = c.mint)
            }
        }
    }
}
