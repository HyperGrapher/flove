package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.HeartFilled
import com.hypergrapher.flove.core.designsystem.Standard
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.onVisible
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.rememberLoop
import com.hypergrapher.flove.core.designsystem.style
import kotlin.math.PI
import kotlin.math.sin

// What fills your cup: seven ways of feeling loved, and how full each of us feels (mockup `m16-cup.html`).

private const val CUP_W = 120f
private const val CUP_H = 134f

/**
 * A cup that fills up to [fill] once and keeps a gentle surface (mockup `.cupsvg`). Mine is rose, the partner's violet.
 * Hearts rise through it. Stands still, full to its level, with "remove animations".
 */
@Composable
fun FillingCup(
    fill: Float,
    mine: Boolean,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = 132.dp,
) {
    val c = FloveTheme.colors
    val animate = rememberAnimationsEnabled()
    var visible by remember { mutableStateOf(false) }
    val wave = rememberLoop(GameMotion.WAVE, visible && animate, rest = 0.2f)
    val level = remember { Animatable(if (animate) 0f else fill) }
    LaunchedEffect(fill) { level.animateTo(fill.coerceIn(0f, 1f), tween(GameMotion.CUP, easing = Standard)) }
    val glass =
        remember {
            PathParser().parsePathString("M18 20L102 20L92 118Q60 128 28 118Z").toPath()
        }
    val handle = remember { PathParser().parsePathString("M101 42q17 2 15 22q-2 17 -19 17").toPath() }
    val heart = remember { MarkShapes().heart }
    val liquid = if (mine) listOf(c.roseIcon, c.rose, c.rosePress) else listOf(c.violet2, c.violet, c.nightViolet)
    val surface = remember { Path() }
    Canvas(
        modifier
            .size(size, size * (CUP_H / CUP_W))
            .onVisible { visible = it }
            .semantics { contentDescription = description },
    ) {
        val unit = this.size.width / CUP_W
        scale(unit, unit, Offset.Zero) {
            drawCircle(
                Brush.radialGradient(listOf(liquid[1].copy(alpha = 0.34f), Color.Transparent), Offset(60f, 76f), 66f),
                66f,
                Offset(60f, 76f),
            )
            drawPath(handle, liquid[0].copy(alpha = 0.7f), style = Stroke(4f, cap = StrokeCap.Round))
            drawPath(glass, c.card.copy(alpha = 0.8f))
            clipPath(glass) {
                val top = 122f - level.value * 94f
                val p = wave.floatValue
                repeat(2) { layer ->
                    surface.waves(top - 3f * (1 - layer), p + layer * 0.45f, if (layer == 0) 4f else 3f)
                    drawPath(
                        surface,
                        Brush.verticalGradient(liquid, top - 6f, 124f),
                        alpha = if (layer == 0) 0.45f else 1f,
                    )
                }
                // three hearts drift up through it and go out at the surface
                repeat(3) { i ->
                    val t = (p + i / 3f) % 1f
                    val y = 118f - (118f - top) * t
                    translate(38f + i * 20f + 3f * sin(t * 2 * PI).toFloat() - 5f, y - 4f) {
                        scale(0.6f, 0.6f, Offset.Zero) {
                            drawPath(heart, Color.White, alpha = 0.42f * sin(t * PI).toFloat())
                        }
                    }
                }
            }
            drawPath(glass, Color.White.copy(alpha = 0.42f), style = Stroke(2.6f, join = StrokeJoin.Round))
            drawLine(Color.White.copy(alpha = 0.32f), Offset(29f, 38f), Offset(34f, 92f), 3f, StrokeCap.Round)
        }
    }
}

private fun Path.waves(
    top: Float,
    phase: Float,
    height: Float,
) {
    rewind()
    moveTo(0f, top)
    var x = 0f
    while (x <= CUP_W) {
        lineTo(x, top + height * sin(2 * PI * (x / 62.0 + phase)).toFloat())
        x += 4f
    }
    lineTo(CUP_W, CUP_H)
    lineTo(0f, CUP_H)
    close()
}

/**
 * One way of feeling loved, rated 0 to 5 (mockup `.way`). Zero has its own small button, so "not lately" is an answer
 * and not a missing one. [description] names a step aloud.
 */
@Composable
fun WayRating(
    icon: ImageVector,
    title: String,
    line: String,
    value: Int?,
    onSelect: (Int) -> Unit,
    description: (Int) -> String,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val warmth = (value ?: 0) / 5f
    val glow by animateFloatAsState(warmth, tween(FloveMotion.SLOW), label = "warmth")
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .drawBehind { drawRect(Glow(c.rose.copy(alpha = 0.26f * glow), 0f, 1f, 1f, 1.1f)) }
            .border(1.dp, c.rose.copy(alpha = 0.10f + 0.3f * warmth), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(icon, if (value != null && value > 0) c.rose else c.text2)
            Column(Modifier.weight(1f)) {
                Text(title, style = FloveTheme.type.label, color = c.text)
                Text(line, style = FloveTheme.type.caption, color = c.text2)
            }
        }
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (step in 0..5) {
                WayStep(step, value, description(step), { onSelect(step) }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun WayStep(
    step: Int,
    value: Int?,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val c = FloveTheme.colors
    val on = value != null && if (step == 0) value == 0 else step <= value
    val pop by springTo(if (step == value) 1f else 0f, "way")
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .height(48.dp)
            .option(step == value, true, onClick)
            .semantics { contentDescription = description }
            .padding(vertical = 3.dp)
            .clip(shape)
            .background(if (on) c.roseSoft else c.fillFaint)
            .border(1.dp, if (on) c.roseLine else c.line, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            when {
                step == 0 -> FloveIcons.Minus
                on -> FloveIcons.HeartFilled
                else -> FloveIcons.Heart
            },
            null,
            Modifier.size(20.dp).graphicsLayer {
                scaleX = 1f + 0.22f * pop
                scaleY = 1f + 0.22f * pop
            },
            tint =
                when {
                    step == 0 && on -> c.roseText
                    on -> c.rose
                    else -> c.text3
                },
        )
    }
}

/** One of the three ways that fill a cup most, with its place. */
@Composable
fun TopWay(
    place: Int,
    text: String,
    mine: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val color = if (mine) c.rose else c.violet2
    Row(
        modifier
            .cardIn(place + 2)
            .fillMaxWidth()
            .background(color.copy(alpha = 0.18f - 0.04f * place), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("$place", style = FloveTheme.type.cardName, color = color)
        Text(text, style = FloveTheme.type.pill, color = c.text)
    }
}
