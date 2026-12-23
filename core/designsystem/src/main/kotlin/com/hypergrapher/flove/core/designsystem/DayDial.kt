package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val DAY = 1440f
private const val FULL = 360f
private const val HOURS = 24
private const val QUARTER = 6

/**
 * A whole day as a ring: midnight at the top, the sky's colours around it, the past part of the couple's day lit from
 * its start to [now], and a heart where the day starts. When [start] changes, the heart travels the short way round.
 * Decorative: [content] in the middle says the time.
 */
@Composable
fun DayDial(
    /** Minutes after midnight. */
    start: Int,
    now: Int,
    modifier: Modifier = Modifier,
    size: Dp = FloveTheme.sizes.dayDial,
    /** Where the lit part begins, when the running day did not start at [start]. */
    litFrom: Int? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = FloveTheme.colors
    val animate = rememberAnimationsEnabled()
    // counts on past 24 hours, so 23:00 to 01:00 is two steps and not twenty-two back
    val at = remember { Animatable(start.toFloat()) }
    var target by remember { mutableFloatStateOf(start.toFloat()) }
    LaunchedEffect(start) {
        val turn = ((start - target) % DAY + DAY + DAY / 2) % DAY - DAY / 2
        target += turn
        at.animateTo(target, tween(if (animate) FloveMotion.COUNT else 0, easing = FloveMotion.easeOut))
    }
    val heart = remember { PathParser().parsePathString(HEART).toPath() }
    val sky =
        remember(colors) {
            listOf(
                colors.indigo,
                colors.indigo,
                colors.peach,
                colors.amber,
                colors.amber,
                colors.rose,
                colors.violet,
                colors.indigo,
            )
        }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            val inset = 18.dp.toPx()
            val box = Size(this.size.width - 2 * inset, this.size.height - 2 * inset)
            // the heart may have travelled below zero or past 24 hours: bring it back into one day
            val from = inOneDay(at.value) / DAY * FULL
            val begun = litFrom?.toFloat() ?: at.value
            val lit = inOneDay(begun) / DAY * FULL
            val lived = inOneDay(now - begun) / DAY * FULL
            val ring = Brush.sweepGradient(sky)
            rotate(-FULL / 4) {
                drawArc(ring, 0f, FULL, false, Offset(inset, inset), box, alpha = 0.24f, style = Stroke(stroke))
                rotate(lit) {
                    // the gradient belongs to the sky, so it turns back
                    drawLived(sky, lit, lived, Offset(inset, inset), box, stroke)
                }
            }
            hourMarks(box.width / 2 - stroke, colors.text3)
            val angle = (from / FULL * 2 * PI - PI / 2).toFloat()
            val radius = box.width / 2
            val place = Offset(center.x + radius * cos(angle), center.y + radius * sin(angle))
            drawCircle(colors.bg, 16.dp.toPx(), place)
            drawCircle(colors.rose.copy(alpha = 0.24f), 16.dp.toPx(), place)
            val unit = 1.dp.toPx() * HEART_SIZE / HEART_UNITS
            translate(place.x - HEART_UNITS / 2 * unit, place.y - 7f * unit) {
                scale(unit, unit, Offset.Zero) { drawPath(heart, colors.rose) }
            }
        }
        content()
    }
}

/** [minutes] as a time of day, 0 up to 24 hours, for any number of whole days before or after. */
private fun inOneDay(minutes: Float): Float = (minutes % DAY + DAY) % DAY

private fun DrawScope.drawLived(
    sky: List<Color>,
    from: Float,
    lived: Float,
    topLeft: Offset,
    box: Size,
    stroke: Float,
) {
    // rotate the colour stops instead of the brush: a sweep gradient always begins at three o'clock
    val turned = List(STOPS + 1) { i -> skyAt(sky, (i.toFloat() / STOPS + from / FULL) % 1f) }
    drawArc(Brush.sweepGradient(turned), 0f, lived, false, topLeft, box, style = Stroke(stroke, cap = StrokeCap.Round))
}

private fun skyAt(
    sky: List<Color>,
    at: Float,
): Color {
    val place = at * (sky.size - 1)
    val i = place.toInt().coerceAtMost(sky.size - 2)
    return androidx.compose.ui.graphics
        .lerp(sky[i], sky[i + 1], place - i)
}

private fun DrawScope.hourMarks(
    radius: Float,
    color: Color,
) {
    repeat(HOURS) { hour ->
        val angle = (hour / HOURS.toFloat() * 2 * PI - PI / 2).toFloat()
        val big = hour % QUARTER == 0
        val outer = radius - 2.dp.toPx()
        val inner = outer - (if (big) 8.dp else 4.dp).toPx()
        drawLine(
            color.copy(alpha = if (big) 0.9f else 0.4f),
            Offset(center.x + inner * cos(angle), center.y + inner * sin(angle)),
            Offset(center.x + outer * cos(angle), center.y + outer * sin(angle)),
            1.5.dp.toPx(),
            StrokeCap.Round,
        )
    }
}

private const val HEART = "M8 14C2 9 0 6 0 4C0 1 2 0 4 0C6 0 7 1 8 2.5C9 1 10 0 12 0C14 0 16 1 16 4C16 6 14 9 8 14Z"
private const val HEART_UNITS = 16f
private const val HEART_SIZE = 17f
private const val STOPS = 24
