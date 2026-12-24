package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The light tint of [color] for small text on a lit card (review design polish L6): the text token where there is one,
 * else half way to the text colour.
 */
internal fun FloveColors.textTint(color: Color): Color =
    when (color) {
        rose -> roseText
        amber -> amberText
        peach -> peachText
        else -> lerp(color, text, 0.5f)
    }

/** The small capitals at the top of a card, in the light tint of what the card is about. */
@Composable
fun CardEyebrow(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier,
) = Text(text.uppercase(), modifier, style = FloveTheme.type.eyebrow, color = FloveTheme.colors.textTint(accent))

private const val HALO_RINGS = 6
private const val HALO_STEP = 2.5f
private const val HALO_ALPHA = 0.34f

/** Light around a card that just changed: a bright border and a soft halo outside it, both as strong as [strength]. */
fun Modifier.cardHalo(
    color: Color,
    radius: Dp,
    strength: () -> Float,
): Modifier =
    drawWithContent {
        drawContent()
        val s = strength()
        if (s > 0f) {
            repeat(HALO_RINGS) { i ->
                val out = (i * HALO_STEP).dp.toPx()
                drawRoundRect(
                    color.copy(alpha = (HALO_ALPHA * s * (1f - i / HALO_RINGS.toFloat())).coerceIn(0f, 1f)),
                    topLeft = Offset(-out, -out),
                    size = Size(size.width + 2 * out, size.height + 2 * out),
                    cornerRadius = CornerRadius(radius.toPx() + out),
                    style = Stroke(HALO_STEP.dp.toPx()),
                )
            }
        }
    }

/** A date as a small calendar leaf: a strip in the event's colour, the day, the month. */
@Composable
fun DateLeaf(
    day: String,
    month: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.md)
    Column(
        modifier
            .widthIn(min = LeafWidth)
            .glowSurface(
                shape,
                c.card2,
                color.copy(alpha = 0.32f),
                Glow(color.copy(alpha = 0.26f), 0.5f, 0f, 1f, 1f),
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.width(LeafWidth).height(LeafStrip).background(color.copy(alpha = 0.85f)))
        Text(day, Modifier.padding(top = 3.dp), style = FloveTheme.type.section, color = c.text)
        Text(
            month,
            Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
            style = FloveTheme.type.mood,
            color = c.textTint(color),
            maxLines = 1,
        )
    }
}

/** Two rings that go out from a round button, one half a turn after the other; at rest one faint ring stays. */
fun Modifier.heartWaves(
    color: Color,
    active: Boolean = true,
): Modifier =
    composed {
        var visible by remember { mutableStateOf(false) }
        val phase = rememberLoop(WAVES, active && visible && rememberAnimationsEnabled(), rest = 0.4f)
        onVisible { visible = it }.drawBehind {
            repeat(2) { i ->
                val p = (phase.floatValue + i * 0.5f) % 1f
                drawCircle(
                    color.copy(alpha = 0.5f * (1f - p)),
                    size.minDimension / 2 + WaveReach.toPx() * p,
                    style = Stroke(1.5.dp.toPx()),
                )
            }
        }
    }

/**
 * One stop on a timeline: a lit dot on a rail and the content beside it. The rail runs through, so the stops of a month
 * read as one line; [last] lets it fade out.
 */
@Composable
fun TimelineStop(
    color: Color,
    modifier: Modifier = Modifier,
    last: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val c = FloveTheme.colors
    Row(
        modifier.fillMaxWidth().drawBehind {
            val x = StopWidth.toPx() / 2
            val dot = center.copy(x = x)
            val line = if (last) dot.y else size.height
            drawLine(c.line2, dot.copy(y = 0f), dot.copy(y = line), 2.dp.toPx())
            drawCircle(color.copy(alpha = 0.25f), 8.dp.toPx(), dot)
            drawCircle(c.bg, 5.5.dp.toPx(), dot)
            drawCircle(color, 4.dp.toPx(), dot)
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(StopWidth + StopGap))
        content()
    }
}

/** Depth for a photo in a list: the edge of a second one behind it, turned a little, when there are more. */
@Composable
fun PhotoStack(
    count: Int,
    modifier: Modifier = Modifier,
    photo: @Composable () -> Unit,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.lg)
    Box(modifier, propagateMinConstraints = true) {
        if (count > 1) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        rotationZ = 9f
                        translationX = 3.dp.toPx()
                    }.background(c.violet.copy(alpha = 0.35f).over(c.card), shape)
                    .border(1.dp, c.violetLine, shape),
            )
        }
        Box(Modifier.border(1.dp, c.line2, shape).clip(shape), propagateMinConstraints = true) { photo() }
        if (count > 1) {
            Box(Modifier.matchParentSize().padding(FloveTheme.spacing.s1), contentAlignment = Alignment.BottomEnd) {
                Text(
                    count.toString(),
                    Modifier
                        .background(c.bg.copy(alpha = 0.78f), CircleShape)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    style = FloveTheme.type.badge,
                    color = c.text,
                )
            }
        }
    }
}

private val LeafWidth = 44.dp
private val LeafStrip = 4.dp
private const val WAVES = 2600
private val WaveReach = 16.dp
private val StopWidth = 16.dp
private val StopGap = 10.dp
