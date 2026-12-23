package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveColors
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.glowSurface
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.designsystem.onVisible
import com.hypergrapher.flove.core.designsystem.over
import com.hypergrapher.flove.core.designsystem.style
import com.hypergrapher.flove.core.model.games.GameType
import kotlin.math.min
import kotlin.math.roundToInt

/** How many rounds of one type we finished. */
@Immutable
data class TypeCount(
    val type: GameType,
    val label: String,
    val count: Int,
)

/** The card around a chart: what it shows and one line about it. */
@Composable
fun ChartCard(
    title: String,
    note: String?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = FloveTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .glowSurface(
                RoundedCornerShape(FloveTheme.radii.panel),
                c.card,
                c.line2,
                Glow(c.violet.copy(alpha = 0.14f), 1f, 0f, 1f, 0.8f, 0.6f),
            ).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            Text(title, Modifier.semantics { heading() }, style = FloveTheme.type.section, color = c.text)
            if (note != null) Text(note, style = FloveTheme.type.caption, color = c.text2)
        }
        content()
    }
}

/** Rounds by type, one bar each in the type's own colour, named and counted next to it (mockup `.typebars`). */
@Composable
fun TypeBars(
    counts: List<TypeCount>,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    var visible by remember { mutableStateOf(false) }
    val most = counts.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    Column(
        modifier.fillMaxWidth().onVisible { visible = it },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        counts.forEachIndexed { i, item ->
            val draw = rememberDraw(visible, delayMillis = i * GameMotion.CARD_STAGGER)
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(item.type.icon, null, Modifier.size(16.dp), tint = item.type.color)
                Text(item.label, Modifier.weight(LABEL_SHARE), style = FloveTheme.type.chip, color = c.text)
                Canvas(Modifier.weight(1f).height(10.dp)) {
                    val round = CornerRadius(4.dp.toPx())
                    drawRoundRect(GameColors.grid, cornerRadius = round)
                    val width = size.width * item.count / most * draw()
                    if (width >
                        0f
                    ) {
                        drawRoundRect(item.type.color, size = Size(width, size.height), cornerRadius = round)
                    }
                }
                Text(
                    item.count.toString(),
                    Modifier.widthIn(min = 20.dp),
                    style = FloveTheme.type.chip,
                    color = c.text2,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

private const val LABEL_SHARE = 0.95f

/** One round on the [TrendChart]; [value] is 0..1. */
@Immutable
data class ChartPoint(
    val value: Float,
    /** "Oct 20 · 7 of 16", shown while a finger is on it. */
    val detail: String,
)

private const val HALF = 0.5f

/**
 * Something about us over time (mockup `.trend`). A tap or a finger moving over it picks the nearest round and says
 * what it was; at rest the last one is told. [top], [middle] and [bottom] name the three grid lines.
 */
@Composable
fun TrendChart(
    points: List<ChartPoint>,
    description: String,
    top: String,
    middle: String,
    bottom: String,
    startLabel: String,
    endLabel: String,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) return
    val c = FloveTheme.colors
    var picked by remember(points) { mutableStateOf(points.lastIndex) }
    var visible by remember { mutableStateOf(false) }
    val draw = rememberDraw(visible, GameMotion.RING)
    Column(
        modifier.fillMaxWidth().onVisible { visible = it },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // two lines from the start, so the chart does not move under the finger (L9)
        Text(
            points[picked].detail,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = FloveTheme.type.label,
            color = c.text,
            minLines = 2,
        )
        Row(Modifier.fillMaxWidth().height(140.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                listOf(top, middle, bottom).forEach { Text(it, style = FloveTheme.type.mood, color = c.text2) }
            }
            Canvas(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .semantics { contentDescription = description }
                    .pointerInput(points) {
                        detectTapGestures { picked = nearest(it.x, size.width.toFloat(), points.size) }
                    }.pointerInput(points) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            picked = nearest(change.position.x, size.width.toFloat(), points.size)
                        }
                    },
            ) { trend(points, picked, draw(), c) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(startLabel, style = FloveTheme.type.mood, color = c.text2)
            Text(endLabel, style = FloveTheme.type.mood, color = c.text2)
        }
    }
}

internal fun nearest(
    x: Float,
    width: Float,
    count: Int,
): Int = (x / width.coerceAtLeast(1f) * (count - 1)).roundToInt().coerceIn(0, count - 1)

private fun DrawScope.trend(
    points: List<ChartPoint>,
    picked: Int,
    progress: Float,
    c: FloveColors,
) {
    val inset = 7.dp.toPx()
    val w = size.width - inset * 2
    val h = size.height - inset * 2
    val dots =
        points.mapIndexed { i, p ->
            val x = if (points.size == 1) HALF else i / (points.size - 1f)
            Offset(inset + w * x, inset + h * (1f - p.value.coerceIn(0f, 1f)))
        }
    listOf(0f, HALF, 1f).forEach {
        val y = inset + h * it
        drawLine(GameColors.grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
    }
    // straight lines: between two rounds nothing was measured, so no curve pretends to know
    val line =
        Path().apply {
            moveTo(dots.first().x, dots.first().y)
            dots.drop(1).forEach { lineTo(it.x, it.y) }
        }
    val area =
        Path().apply {
            addPath(line)
            lineTo(dots.last().x, size.height)
            lineTo(dots.first().x, size.height)
            close()
        }
    clipRect(right = size.width * progress) {
        drawPath(area, Brush.verticalGradient(listOf(c.violet.copy(alpha = 0.3f), c.violet.copy(alpha = 0f))))
        drawPath(line, c.violet2, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val at = dots[picked]
        drawLine(c.text3, Offset(at.x, 0f), Offset(at.x, size.height), 1.dp.toPx())
        dots.forEachIndexed { i, dot ->
            val r = (if (i == picked) 6.dp else 4.dp).toPx()
            drawCircle(c.card, r + 2.dp.toPx(), dot)
            drawCircle(if (i == picked) c.text else c.violet2, r, dot)
        }
    }
}
