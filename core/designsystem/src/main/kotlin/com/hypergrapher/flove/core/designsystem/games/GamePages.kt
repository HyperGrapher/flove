package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.cardClick
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.mix
import com.hypergrapher.flove.core.designsystem.onVisible
import com.hypergrapher.flove.core.designsystem.over
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.rememberLoop
import com.hypergrapher.flove.core.designsystem.tintedCard
import com.hypergrapher.flove.core.model.games.GameType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The building blocks of the game pages: the type page, a round's intro, history and a past round.

private const val HERO_ORBIT = 40_000
private const val ORBIT_SET = 0.5f
private const val ORBIT_FADE = 0.4f
private val OrbitSize = 230.dp

/** What a small pill in the hero says. */
data class HeroPill(
    val icon: ImageVector,
    val text: String,
)

/** The big picture of a game's page: its light, what it is drawn with, and its background's name in `art/README.md`. */
class HeroMark(
    val color: Color,
    val art: String?,
    val draw: @Composable () -> Unit,
)

/** The hero of one of the seven game types. */
@Composable
fun GameHero(
    type: GameType,
    eyebrow: String,
    title: String,
    line: String,
    pills: List<HeroPill>,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit = {},
) = GameHero(
    HeroMark(type.color, heroArt(type)) { TypeMark(type, size = 114.dp) },
    eyebrow,
    title,
    line,
    pills,
    modifier,
    content,
)

/**
 * The top of a type page and of a round's intro (mockup `.ihero`): the big mark on a slow dashed orbit, in the type's
 * light. It fills the top of the screen; [content] follows below the pills.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameHero(
    mark: HeroMark,
    eyebrow: String,
    title: String,
    line: String,
    pills: List<HeroPill>,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val c = FloveTheme.colors
    var visible by remember { mutableStateOf(false) }
    val phase = rememberLoop(HERO_ORBIT, visible && rememberAnimationsEnabled(), rest = 0.08f)
    Box(modifier.fillMaxWidth().onVisible { visible = it }) {
        ArtBackground(
            mark.art,
            mark.color,
            Modifier.matchParentSize().fadeBottom(c.bg),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .drawBehind { orbit(phase.floatValue, mark.color, c.rose, 44.dp.toPx() + OrbitSize.toPx() / 2) }
                .padding(top = 64.dp, start = 20.dp, end = 20.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                eyebrow.uppercase(),
                style = FloveTheme.type.eyebrow,
                color = mark.color.mix(0.75f, Color.White),
                textAlign = TextAlign.Center,
            )
            Box(Modifier.height(124.dp), contentAlignment = Alignment.Center) { mark.draw() }
            Text(
                title,
                Modifier.semantics { heading() },
                style = FloveTheme.type.gameTitle,
                color = c.text,
                textAlign = TextAlign.Center,
            )
            Text(
                line,
                Modifier.padding(top = 6.dp).widthIn(max = 300.dp),
                style = FloveTheme.type.body,
                color = c.text2,
                textAlign = TextAlign.Center,
            )
            FlowRow(
                Modifier.padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) { pills.forEach { SmallPill(it.text, icon = it.icon) } }
            content()
        }
    }
}

private fun heroArt(type: GameType) = "type-" + type.key.replace('_', '-')

/** The hero melts into the page instead of ending in a line. */
private fun Modifier.fadeBottom(page: Color): Modifier =
    drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(0.62f to page.copy(alpha = 0f), 1f to page))
    }

private fun DrawScope.orbit(
    phase: Float,
    color: Color,
    second: Color,
    centerY: Float,
) {
    val radius = OrbitSize.toPx() / 2
    val center = Offset(size.width / 2, centerY)
    drawCircle(
        Brush.verticalGradient(
            0.5f to color.copy(alpha = 0.36f),
            0.78f to color.copy(alpha = 0f),
            startY = center.y - radius,
            endY = center.y + radius,
        ),
        radius,
        center,
        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()))),
    )
    listOf(color to phase, second to phase + 0.5f).forEach { (dot, at) ->
        val angle = at * 2 * PI
        val place = center + Offset(sin(angle).toFloat(), -cos(angle).toFloat()) * radius
        // they set behind the title and rise again on the other side
        val shown = ((ORBIT_SET + cos(angle).toFloat()) / ORBIT_FADE).coerceIn(0f, 1f)
        if (shown == 0f) return@forEach
        drawCircle(
            Brush.radialGradient(listOf(dot.copy(alpha = 0.55f * shown), dot.copy(alpha = 0f)), place, 14.dp.toPx()),
            14.dp.toPx(),
            place,
        )
        drawCircle(dot.copy(alpha = shown), 5.dp.toPx(), place)
    }
}

data class GameStep(
    val icon: ImageVector,
    val title: String,
    val text: String,
)

/** How a round goes, step by step, joined by a fading line (mockup `.steps`). */
@Composable
fun StepList(
    steps: List<GameStep>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val tile = RoundedCornerShape(FloveTheme.radii.tile)
    Column(modifier) {
        steps.forEachIndexed { i, step ->
            Row(
                Modifier
                    .cardIn(i + 1)
                    .fillMaxWidth()
                    .drawBehind {
                        if (i == steps.lastIndex) return@drawBehind
                        val top = 54.dp.toPx()
                        val bottom = size.height + 4.dp.toPx()
                        drawRect(
                            Brush.verticalGradient(
                                listOf(color.copy(alpha = 0.5f), color.copy(alpha = 0f)),
                                top,
                                bottom,
                            ),
                            Offset(19.dp.toPx(), top),
                            Size(2.dp.toPx(), bottom - top),
                        )
                    }.padding(vertical = 10.dp)
                    .semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .background(color.copy(alpha = 0.14f), tile)
                        .border(1.dp, color.copy(alpha = 0.32f), tile),
                    contentAlignment = Alignment.Center,
                ) { Icon(step.icon, null, Modifier.size(18.dp), tint = color) }
                Column(Modifier.weight(1f)) {
                    Text("${i + 1}. ${step.title}", style = FloveTheme.type.cardName, color = c.text)
                    Text(step.text, Modifier.padding(top = 2.dp), style = FloveTheme.type.small, color = c.text2)
                }
            }
        }
    }
}

/** A kind word in a quiet box (mockup `.kind`). */
@Composable
fun KindNote(
    text: AnnotatedString,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = FloveTheme.colors.mint,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.lg)
    Row(
        modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.03f), shape)
            .border(1.dp, c.line, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, Modifier.padding(top = 1.dp).size(16.dp), tint = tint)
        Text(text, style = FloveTheme.type.small, color = c.text2)
    }
}

/** One of the two ways to play a round (mockup `.mode`); a mode that is not possible now says why in [text]. */
@Composable
fun ModeCard(
    icon: ImageVector,
    title: String,
    text: String,
    selected: Boolean,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    badge: (@Composable () -> Unit)? = null,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(shape)
            .background(if (selected) tintedCard(color, 0.18f, c.card) else tintedCard(c.card, 1f, c.card))
            .border(1.dp, if (selected) color else c.line2, shape)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(14.dp)
            .alpha(if (enabled) 1f else 0.55f),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, Modifier.size(20.dp), tint = if (selected) color else c.text2)
            badge?.invoke()
        }
        Text(title, style = FloveTheme.type.cardName, color = c.text)
        Text(text, style = FloveTheme.type.caption, color = c.text2)
    }
}

/** A comfort level to choose (mockup `.lvlb`): its depth as dots, its name and what it is about. */
@Composable
fun LevelRow(
    depth: Int,
    title: String,
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) tintedCard(c.rose, 0.18f, c.card) else tintedCard(c.card, 1f, c.card))
            .border(1.dp, if (selected) c.rose else c.line2, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DepthDots(depth, c.rose, size = 8.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = FloveTheme.type.cardName, color = c.text)
            Text(text, Modifier.padding(top = 2.dp), style = FloveTheme.type.caption, color = c.text2)
        }
    }
}

/** What a finished or open round says in a list. */
data class RoundLook(
    val type: GameType,
    val title: String,
    val meta: String,
    /** "In sync on 11 of 16", or the state of an open round. */
    val result: String,
    val sub: String? = null,
    val matched: List<Boolean?> = emptyList(),
    val open: Boolean = false,
)

/** A round in a list (mockup `.sess`): the type's bar and mark, the result and its little strip of matches. */
@Composable
fun RoundRow(
    round: RoundLook,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    plate: Boolean = true,
) {
    val c = FloveTheme.colors
    val color = round.type.color
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    val bright = color.mix(0.82f, Color.White)
    Row(
        modifier
            .cardClick(onClick)
            .fillMaxWidth()
            .clip(shape)
            .background(tintedCard(color, if (round.open) 0.12f else 0.05f, c.card))
            .border(1.dp, if (round.open) color.copy(alpha = 0.36f) else c.line, shape)
            .drawBehind {
                val inset = 14.dp.toPx()
                drawRoundRect(
                    color,
                    Offset(0f, inset),
                    Size(3.dp.toPx(), size.height - inset * 2),
                    CornerRadius(3.dp.toPx()),
                )
            }.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (plate) TypePlate(round.type)
        Column(Modifier.weight(1f)) {
            Text(
                round.title,
                style = FloveTheme.type.cardName,
                color = c.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                round.meta,
                style = FloveTheme.type.caption,
                color = c.text2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(if (round.open) FloveIcons.Play else FloveIcons.Heart, null, Modifier.size(13.dp), tint = bright)
                Text(round.result, style = FloveTheme.type.pill, color = bright)
            }
            round.sub?.let {
                Text(it, Modifier.padding(top = 2.dp), style = FloveTheme.type.caption, color = c.text2)
            }
            if (round.matched.isNotEmpty()) MiniStrip(round.matched, color, Modifier.padding(top = 7.dp))
        }
        Icon(FloveIcons.ChevronRight, null, Modifier.size(18.dp), tint = c.text3)
    }
}

/** A type in a switcher or filter row (mockup `.tsw`): its mark at rest and its name. */
@Composable
fun TypeTab(
    type: GameType,
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    Row(
        modifier
            .clip(CircleShape)
            .background(if (selected) type.color.copy(alpha = 0.18f).over(c.card) else c.card)
            .border(1.dp, if (selected) type.color else c.line2, CircleShape)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(start = 10.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TypeMark(type, size = 26.dp, animate = false)
        Text(name, style = FloveTheme.type.chip, color = if (selected) c.text else c.text2, maxLines = 1)
    }
}

/** A prompt in the deck sheet: seen before or not, its text, and how deep it goes. */
@Composable
fun PromptRow(
    text: String,
    depth: Int,
    seen: Boolean,
    stateLabel: String,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .semantics(mergeDescendants = true) { stateDescription = stateLabel },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(22.dp)
                .background(if (seen) c.mint.copy(alpha = 0.16f) else Color.Transparent, CircleShape)
                .border(1.dp, if (seen) c.mint.copy(alpha = 0.4f) else c.line2, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (seen) Icon(FloveIcons.Check, null, Modifier.size(12.dp), tint = c.mint) }
        Text(text, Modifier.weight(1f), style = FloveTheme.type.small, color = if (seen) c.text2 else c.text)
        DepthDots(depth, c.rose)
    }
}

/** When one of us played, in their own time (mockup past round). */
@Composable
fun PlayedBox(
    name: String,
    time: String,
    face: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.lg)
    Row(
        modifier
            .background(Color.White.copy(alpha = 0.03f), shape)
            .border(1.dp, c.line, shape)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        face()
        Column(Modifier.weight(1f)) {
            Text(name, style = FloveTheme.type.cardName, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(time, style = FloveTheme.type.caption, color = c.text2)
        }
    }
}

/** A card of a past round: its verdict and question; it opens to what we said (mockup past round, "Every card"). */
@Composable
fun FoldCard(
    question: String,
    icon: ImageVector,
    tint: Color,
    open: Boolean,
    stateLabel: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "fold")
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (open) tintedCard(tint, 0.08f, c.card) else tintedCard(c.card, 1f, c.card))
            .border(1.dp, if (open) c.line2 else c.line, shape),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .cardClick(onToggle)
                .semantics { stateDescription = stateLabel }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(30.dp).background(tint.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, Modifier.size(15.dp), tint = tint) }
            Text(question, Modifier.weight(1f), style = FloveTheme.type.cardName, color = c.text)
            Icon(FloveIcons.ChevronDown, null, Modifier.size(18.dp).rotate(turn), tint = c.text3)
        }
        AnimatedVisibility(open) {
            Column(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    }
}

/** A section title with a quiet remark at its end. */
@Composable
fun NotedHeader(
    title: String,
    note: String?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            title,
            Modifier.weight(1f).semantics { heading() },
            style = FloveTheme.type.section,
            color = FloveTheme.colors.text,
        )
        note?.let {
            Text(
                it,
                Modifier.widthIn(max = 170.dp),
                style = FloveTheme.type.caption,
                color = FloveTheme.colors.text2,
                textAlign = TextAlign.End,
            )
        }
    }
}
