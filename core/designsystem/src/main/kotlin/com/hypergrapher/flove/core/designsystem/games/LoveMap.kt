package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveColors
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.LocalWindowClass
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.dashedBorder
import com.hypergrapher.flove.core.designsystem.glowSurface
import com.hypergrapher.flove.core.designsystem.onVisible
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** One part of us on the love map. Both shares are 0..1. */
@Immutable
data class LoveMapPetal(
    val label: String,
    /** How much of what the decks ask about it we have both answered. */
    val explored: Float,
    /** How often our guesses about it landed; null while there was nothing to guess. */
    val inSync: Float?,
    /** What a tap on it says. */
    val detail: String,
)

private const val FULL_TURN = 2 * PI
private const val STAGGER = 0.35f
private const val CORE = 0.14f
private const val LABEL_GAP = 7
private const val LABEL_HEIGHT = 18
private const val LABEL_ROOM = 88

/** The petal under a point given from the centre, clockwise from the top. */
internal fun petalAt(
    x: Float,
    y: Float,
    count: Int,
): Int {
    val angle = (atan2(y, x) + PI / 2 + FULL_TURN) % FULL_TURN
    return (angle / FULL_TURN * count).roundToInt() % count
}

/**
 * Our love map as a flower: one petal for each part of us. The wide violet petal grows with what we explored, the
 * narrow rose one in it with how often our guesses landed. A part we have not guessed about yet has no rose at all,
 * which a radar line could not say. A tap on a petal tells its numbers.
 */
@Composable
fun LoveMapChart(
    petals: List<LoveMapPetal>,
    description: String,
    hint: String,
    modifier: Modifier = Modifier,
    progress: Float? = null,
) {
    val c = FloveTheme.colors
    val measurer = rememberTextMeasurer()
    val style = FloveTheme.type.mood.copy(textAlign = TextAlign.Center)
    var picked by remember(petals.size) { mutableStateOf<Int?>(null) }
    var visible by remember { mutableStateOf(false) }
    val draw = rememberDraw(visible, GameMotion.RING)
    Column(
        modifier.fillMaxWidth().onVisible { visible = it },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(if (LocalWindowClass.current.compact) 236.dp else 250.dp)
                .semantics {
                    contentDescription = description
                    // the petals can be reached without pointing at them (L10)
                    customActions =
                        petals.mapIndexed { i, petal ->
                            CustomAccessibilityAction(petal.label) {
                                picked = i
                                true
                            }
                        }
                }.pointerInput(petals.size) {
                    detectTapGestures {
                        val hit = petalAt(it.x - size.width / 2f, it.y - size.height / 2f, petals.size)
                        picked = if (picked == hit) null else hit
                    }
                }.drawWithCache {
                    // Labels and paths are made once per size, data and pick; a frame of the animation only scales (M4).
                    if (petals.isEmpty()) return@drawWithCache onDrawBehind {}
                    val center = Offset(size.width / 2, size.height / 2)
                    val room = LABEL_ROOM.dp.toPx().toInt()
                    val labels =
                        petals.mapIndexed { i, petal ->
                            val ink = style.copy(color = if (picked == i) c.text else c.text2)
                            measurer.measure(petal.label, ink, constraints = Constraints(maxWidth = room))
                        }
                    val radius = radiusFor(size, labels.map { it.size.width })
                    val flower = petals.mapIndexed { i, petal -> petalShape(petal, i, petals.size, center, radius, c) }
                    onDrawBehind {
                        listOf(0.5f, 1f).forEach {
                            drawCircle(GameColors.grid, radius * it, center, style = Stroke(1.dp.toPx()))
                        }
                        flower.forEachIndexed { i, shape ->
                            val local =
                                ((progress ?: draw()) * (1 + STAGGER) - STAGGER * i / petals.size).coerceIn(0f, 1f)
                            val faded = picked != null && picked != i
                            petal(shape, center, local, if (faded) 0.35f else 1f, c)
                            val text = labels[i]
                            val angle = shape.angle
                            val at = center + Offset(cos(angle), sin(angle)) * (radius + LABEL_GAP.dp.toPx())
                            drawText(
                                text,
                                topLeft =
                                    Offset(
                                        at.x - text.size.width * (1 - lean(angle)) / 2,
                                        at.y - text.size.height * (1 - sin(angle)) / 2,
                                    ),
                            )
                        }
                        drawCircle(c.card, radius * CORE * 0.7f, center)
                        drawCircle(c.violetLine, radius * CORE * 0.7f, center, style = Stroke(1.dp.toPx()))
                    }
                },
        )
        Text(
            picked?.let { petals.getOrNull(it)?.detail } ?: hint,
            Modifier.fillMaxWidth().heightIn(min = 38.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = FloveTheme.type.small,
            color = if (picked != null) c.text else c.text2,
            textAlign = TextAlign.Center,
        )
    }
}

/** Labels start beside their petal instead of centred on it, so neighbours at the top and bottom don't touch. */
private fun lean(angle: Float) = (cos(angle) * 1.8f).coerceIn(-1f, 1f)

/** The largest flower whose labels, [widths] px wide, all stay on the canvas. */
private fun Density.radiusFor(
    size: Size,
    widths: List<Int>,
): Float {
    val gap = LABEL_GAP.dp.toPx()
    val sides =
        widths.mapIndexed { i, width ->
            val angle = (FULL_TURN * i / widths.size - PI / 2).toFloat()
            val across = abs(cos(angle))
            if (across < 0.1f) Float.MAX_VALUE else (size.width / 2 - width * (1 + abs(lean(angle))) / 2) / across - gap
        }
    return min(sides.min(), size.height / 2 - gap - LABEL_HEIGHT.dp.toPx())
}

/** One petal's paths at their full size. A frame of the growing flower scales them about the centre. */
private class PetalShape(
    val angle: Float,
    val track: Path,
    val explored: Filled?,
    val inSync: Filled?,
) {
    /** [full] is how far the petal reaches once grown, [core] how far it reaches before it starts. */
    class Filled(
        val path: Path,
        val brush: Brush?,
        val full: Float,
        val core: Float,
    ) {
        fun scaleAt(progress: Float) = (core + (full - core) * progress) / full
    }
}

private fun petalShape(
    petal: LoveMapPetal,
    index: Int,
    count: Int,
    center: Offset,
    radius: Float,
    c: FloveColors,
): PetalShape {
    val angle = (FULL_TURN * index / count - PI / 2).toFloat()
    val half = (PI / count).toFloat()
    val core = radius * CORE

    fun reach(share: Float) = radius * (CORE + (1 - CORE) * share.coerceIn(0f, 1f))
    val explored =
        petal.explored.takeIf { it > 0f }?.let {
            val colors = listOf(c.violet.copy(alpha = 0.18f), c.violet2.copy(alpha = 0.62f))
            val brush = Brush.radialGradient(colors, center, radius)
            PetalShape.Filled(petalPath(center, angle, reach(it), half * 0.86f), brush, reach(it), core)
        }
    val inSync =
        petal.inSync?.let {
            PetalShape.Filled(petalPath(center, angle, reach(it), half * 0.40f), null, reach(it), core)
        }
    return PetalShape(angle, petalPath(center, angle, radius, half * 0.86f), explored, inSync)
}

private fun DrawScope.petal(
    shape: PetalShape,
    center: Offset,
    progress: Float,
    alpha: Float,
    c: FloveColors,
) {
    drawPath(shape.track, GameColors.grid)
    shape.explored?.let {
        val k = it.scaleAt(progress)
        scale(k, center) {
            drawPath(it.path, checkNotNull(it.brush), alpha)
            drawPath(it.path, c.violet2, alpha, Stroke(1.5.dp.toPx() / k, join = StrokeJoin.Round))
        }
    }
    shape.inSync?.let {
        val k = it.scaleAt(progress)
        scale(k, center) {
            drawPath(it.path, c.rose.copy(alpha = 0.75f), alpha)
            drawPath(it.path, c.card, alpha, Stroke(1.dp.toPx() / k, join = StrokeJoin.Round))
        }
        val tip = center + Offset(cos(shape.angle), sin(shape.angle)) * (it.full * k)
        drawCircle(c.rose, 3.dp.toPx(), tip, alpha)
    }
}

/** A petal from the centre to [reach]: slim at the bottom, round at the top. */
private fun petalPath(
    center: Offset,
    angle: Float,
    reach: Float,
    half: Float,
): Path {
    fun at(
        distance: Float,
        turn: Float,
    ) = center + Offset(cos(angle + turn), sin(angle + turn)) * distance
    val tip = at(reach, 0f)
    val left = at(reach * 0.55f, -half) to at(reach * 1.04f, -half * 0.95f)
    val right = at(reach * 1.04f, half * 0.95f) to at(reach * 0.55f, half)
    return Path().apply {
        moveTo(center.x, center.y)
        cubicTo(left.first.x, left.first.y, left.second.x, left.second.y, tip.x, tip.y)
        cubicTo(right.first.x, right.first.y, right.second.x, right.second.y, center.x, center.y)
        close()
    }
}

/** The love map with its headline and what its two colours mean (mockup `.lmap`). */
@Composable
fun LoveMapCard(
    eyebrow: String,
    title: String,
    exploredLabel: String,
    syncLabel: String,
    modifier: Modifier = Modifier,
    chart: @Composable () -> Unit,
) {
    val c = FloveTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .glowSurface(
                RoundedCornerShape(FloveTheme.radii.x2l),
                c.card,
                c.violetLine,
                Glow(c.violet.copy(alpha = 0.26f), 0.5f, 0.45f, 0.9f, 0.6f),
                Glow(c.rose.copy(alpha = 0.10f), 1f, 1f, 0.8f, 0.6f),
            ).padding(vertical = 16.dp, horizontal = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            eyebrow.uppercase(),
            Modifier.padding(horizontal = 10.dp),
            style = FloveTheme.type.eyebrow,
            color = c.violet2,
        )
        Text(
            title,
            Modifier.padding(horizontal = 10.dp).semantics { heading() },
            style = FloveTheme.type.option,
            color = c.text,
        )
        chart()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        ) {
            LegendMark(exploredLabel, c.violet2, 14.dp, Modifier.weight(1f, fill = false))
            LegendMark(syncLabel, c.rose, 7.dp, Modifier.weight(1f, fill = false))
        }
    }
}

@Composable
private fun LegendMark(
    text: String,
    color: Color,
    height: Dp,
    modifier: Modifier,
) = Row(
    modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    // as wide and as narrow as the petals it stands for
    Box(Modifier.size(18.dp, height).background(color, CircleShape))
    Text(text, style = FloveTheme.type.caption, color = FloveTheme.colors.text2)
}

/** Something that comes in a later version, clearly not there yet: a dashed card that cannot be tapped. */
@Composable
fun LaterCard(
    title: String,
    text: String,
    icon: ImageVector,
    badge: String,
    modifier: Modifier = Modifier,
    note: (@Composable () -> Unit)? = null,
) {
    val c = FloveTheme.colors
    Column(
        modifier.fillMaxWidth().dashedBorder(RoundedCornerShape(FloveTheme.radii.xl), c.violetLine).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(icon, c.violet2)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = FloveTheme.type.label, color = c.text)
                Text(text, style = FloveTheme.type.small, color = c.text2)
            }
            Text(
                badge,
                Modifier
                    .background(c.amber.copy(alpha = 0.12f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                style = FloveTheme.type.mood,
                color = GameColors.amberText,
            )
        }
        note?.invoke()
    }
}
