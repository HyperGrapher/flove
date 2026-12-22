package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveFontFamily
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Linear
import com.hypergrapher.flove.core.designsystem.Standard
import com.hypergrapher.flove.core.designsystem.keyframe
import com.hypergrapher.flove.core.designsystem.onVisible
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.rememberLoop
import com.hypergrapher.flove.core.model.games.GameType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

private const val UNIT = 72f

/** One loop of each mark in milliseconds, and the pose it holds when it stands still. */
private val GameType.loop: Pair<Int, Float>
    get() =
        when (this) {
            GameType.KnowMe -> 3200 to 0.6f
            GameType.ThisOrThat -> 2400 to 0.9f
            GameType.MostLikely -> 2600 to 0.25f
            GameType.DeepTalk -> 3000 to 0.7f
            GameType.SamePage -> 3000 to 0.58f
            GameType.WishList -> 2800 to 0.9f
            GameType.GrowTogether -> 3000 to 0.7f
        }

/**
 * The animated mark of a game type (docs/design/13-explore-games.md §11, mockup `.em`): two circles that meet in a
 * heart, two halves that flip, a star between two faces, a ladder that lights up, two dots that meet, a card that
 * swipes off, three sprouts. Drawn on one Canvas in a 72-unit square. It stands still with [animate] off, off screen,
 * and with the system's "remove animations"; [phase] pins one frame (gallery and tests).
 */
@Composable
fun TypeMark(
    type: GameType,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    animate: Boolean = true,
    phase: Float? = null,
) {
    val (duration, rest) = type.loop
    var visible by remember { mutableStateOf(false) }
    val enabled = rememberAnimationsEnabled()
    val loop = rememberLoop(duration, running = animate && visible && enabled && phase == null, rest = rest)
    val background = FloveTheme.colors.bg
    val measurer = rememberTextMeasurer()
    val shapes = remember { MarkShapes() }
    Canvas(modifier.size(size).onVisible { visible = it }) {
        val at = phase ?: loop.floatValue
        val unit = this.size.minDimension / UNIT
        scale(unit, unit, pivot = Offset.Zero) {
            when (type) {
                GameType.KnowMe -> knowMe(at, shapes)
                GameType.ThisOrThat -> thisOrThat(at, measurer)
                GameType.MostLikely -> mostLikely(at, shapes)
                GameType.DeepTalk -> deepTalk(at, shapes)
                GameType.SamePage -> samePage(at, background, shapes)
                GameType.WishList -> wishList(at, shapes)
                GameType.GrowTogether -> growTogether(at, shapes)
            }
        }
    }
}

internal class MarkShapes {
    /** The gradients are in the mark's own units, so one of each serves every frame and size (review M14 L10). */
    private val brushes = HashMap<Any, Brush>()

    fun brush(
        key: Any,
        make: () -> Brush,
    ): Brush = brushes.getOrPut(key, make)

    /** 16 x 14 heart. */
    val heart: Path = PathParser().parsePathString(HEART).toPath()

    /** 20 x 20 five-point star. */
    val star: Path =
        Path().apply {
            STAR.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * 20f, y * 20f) else lineTo(x * 20f, y * 20f) }
            close()
        }

    /** 16 x 10 leaf with two sharp corners. */
    val leaf: Path =
        Path().apply {
            addRoundRect(
                RoundRect(Rect(0f, 0f, 16f, 10f), topRight = CornerRadius(10f), bottomLeft = CornerRadius(10f)),
            )
        }
}

private const val HEART =
    "M8 14C2 9 0 6 0 4C0 1 2 0 4 0C6 0 7 1 8 2.5C9 1 10 0 12 0C14 0 16 1 16 4C16 6 14 9 8 14Z"

private val STAR =
    listOf(
        0.5f to 0f,
        0.61f to 0.35f,
        0.98f to 0.35f,
        0.68f to 0.57f,
        0.79f to 0.91f,
        0.5f to 0.7f,
        0.21f to 0.91f,
        0.32f to 0.57f,
        0.02f to 0.35f,
        0.39f to 0.35f,
    )

private fun DrawScope.knowMe(
    p: Float,
    shapes: MarkShapes,
) {
    val c = GameType.KnowMe.color
    val blush = Color(0xFFFF9BBE)
    val shift = keyframe(p, Standard, 0f to -4f, 0.45f to 6f, 0.7f to 6f, 1f to -4f)
    val left = Offset(26f + shift, 36f)
    val right = Offset(46f - shift, 36f)
    drawCircle(c.copy(alpha = 0.22f), 20f, left)
    drawCircle(Color(0xFFE8457A).copy(alpha = 0.18f), 20f, right)
    drawCircle(c, 18.75f, left, style = Stroke(2.5f))
    drawCircle(blush, 18.75f, right, style = Stroke(2.5f))
    val grow = keyframe(p, Standard, 0f to 0f, 0.35f to 0f, 0.5f to 1f, 0.7f to 1f, 1f to 0f)
    if (grow > 0f) {
        scale(grow, grow, Offset(36f, 36f)) {
            translate(28f, 29f) { drawPath(shapes.heart, Color.White, alpha = grow.coerceIn(0f, 1f)) }
        }
    }
}

private fun DrawScope.thisOrThat(
    p: Float,
    measurer: TextMeasurer,
) {
    drawRoundRect(Color.White.copy(alpha = 0.12f), Offset(33f, 8f), Size(6f, 56f), CornerRadius(3f))
    totHalf(p, 6f, GameType.ThisOrThat.color, "A", measurer)
    totHalf((p + 0.5f) % 1f, 38f, GameColors.totLight, "B", measurer)
}

private fun DrawScope.totHalf(
    p: Float,
    left: Float,
    color: Color,
    letter: String,
    measurer: TextMeasurer,
) {
    val turn = keyframe(p, Standard, 0f to 0f, 0.2f to 180f, 0.35f to 360f, 1f to 360f)
    val grow = keyframe(p, Standard, 0f to 1f, 0.2f to 1.08f, 0.35f to 1f, 1f to 1f)
    val width = cos(turn * PI / 180).toFloat()
    val pivot = Offset(left + 14f, 36f)
    scale(abs(width).coerceAtLeast(0.04f) * grow, grow, pivot) {
        drawRoundRect(color, Offset(left, 14f), Size(28f, 44f), CornerRadius(10f))
        if (width > 0f) letter(measurer, letter, pivot, GameColors.ink, 15f)
    }
}

private fun DrawScope.letter(
    measurer: TextMeasurer,
    text: String,
    center: Offset,
    color: Color,
    units: Float,
) {
    // The canvas is scaled to 72 units, so the font size in units has to leave out density and font scale.
    val size = TextUnit(units / (density * fontScale), androidx.compose.ui.unit.TextUnitType.Sp)
    val style = TextStyle(fontFamily = FloveFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = size)
    val layout = measurer.measure(text, style)
    drawText(layout, color, center - Offset(layout.size.width / 2f, layout.size.height / 2f))
}

private fun DrawScope.mostLikely(
    p: Float,
    shapes: MarkShapes,
) {
    face(shapes, Offset(19f, 48f), Color(0xFF6366F1), Color(0xFF8B5CF6), look = 1f)
    face(shapes, Offset(53f, 48f), Color(0xFFE8457A), Color(0xFFF472B6), look = -1f)
    val spring = GameMotion.spring
    val x = keyframe(p, spring, 0f to -16f, 0.25f to 0f, 0.5f to 16f, 0.75f to 0f, 1f to -16f)
    val y = keyframe(p, spring, 0f to 10f, 0.25f to -4f, 0.5f to 10f, 0.75f to -4f, 1f to 10f)
    val turn = keyframe(p, spring, 0f to -20f, 0.25f to 0f, 0.5f to 20f, 0.75f to 0f, 1f to -20f)
    translate(26f + x, 4f + y) {
        rotate(turn, Offset(10f, 10f)) { drawPath(shapes.star, GameType.MostLikely.color) }
    }
}

/** A round face with two eyes and a small smile, looking a little toward the other one. */
private fun DrawScope.face(
    shapes: MarkShapes,
    center: Offset,
    from: Color,
    to: Color,
    look: Float,
) {
    drawCircle(
        shapes.brush(center) {
            Brush.linearGradient(listOf(from, to), center - Offset(14f, 14f), center + Offset(14f, 14f))
        },
        14f,
        center,
    )
    val eyes = center + Offset(look * 1.5f, -2.5f)
    drawCircle(Color.White, 1.7f, eyes - Offset(4.2f, 0f))
    drawCircle(Color.White, 1.7f, eyes + Offset(4.2f, 0f))
    drawArc(
        color = Color.White,
        startAngle = 25f,
        sweepAngle = 130f,
        useCenter = false,
        topLeft = eyes + Offset(-4.2f, -0.5f),
        size = Size(8.4f, 7.4f),
        style = Stroke(1.8f, cap = StrokeCap.Round),
    )
}

private fun DrawScope.deepTalk(
    p: Float,
    shapes: MarkShapes,
) {
    val c = GameType.DeepTalk.color
    listOf(14f to 56f, 18f to 40f, 22f to 24f).forEachIndexed { i, (inset, top) ->
        val at = (p - i * 0.15f + 1f) % 1f
        val lit = keyframe(at, Linear, 0f to 0f, 0.1f to 0f, 0.25f to 1f, 0.8f to 1f, 1f to 0f)
        val size = Size(UNIT - inset * 2, 6f)
        if (lit > 0f) {
            repeat(3) { ring ->
                val grow = (ring + 1) * 2f
                drawRoundRect(
                    c.copy(alpha = 0.13f * lit),
                    Offset(inset - grow, top - grow),
                    Size(size.width + grow * 2, size.height + grow * 2),
                    CornerRadius(3f + grow),
                )
            }
        }
        drawRoundRect(lerp(Color.White.copy(alpha = 0.1f), c, lit), Offset(inset, top), size, CornerRadius(3f))
    }
    val dot = keyframe(p, Linear, 0f to 0.2f, 0.3f to 0.2f, 0.5f to 1f, 0.85f to 1f, 1f to 0.2f)
    val center = Offset(36f, 11f)
    val halo =
        shapes.brush(GameType.DeepTalk) {
            Brush.radialGradient(listOf(c.copy(alpha = 0.8f), c.copy(alpha = 0f)), center, 14f)
        }
    drawCircle(halo, 14f, center, alpha = dot)
    drawCircle(Color.White.copy(alpha = dot), 5f * (0.5f + dot / 2), center)
}

private fun DrawScope.samePage(
    p: Float,
    background: Color,
    shapes: MarkShapes,
) {
    val c = GameType.SamePage.color
    val faint = Color.White.copy(alpha = 0.08f)
    drawRoundRect(
        shapes.brush(GameType.SamePage) { Brush.horizontalGradient(listOf(faint, c, faint), 6f, 66f) },
        Offset(6f, 35f),
        Size(60f, 3f),
        CornerRadius(2f),
    )
    val left = keyframe(p, Standard, 0f to 0f, 0.45f to 17f, 0.75f to 17f, 1f to 0f)
    val right = keyframe(p, Standard, 0f to 0f, 0.45f to -17f, 0.75f to -17f, 1f to 0f)
    listOf(Offset(12.5f + left, 36.5f) to Color(0xFF8B5CF6), Offset(59.5f + right, 36.5f) to Color(0xFFE8457A))
        .forEach { (center, color) ->
            drawCircle(background, 8f, center)
            drawCircle(color, 6f, center)
        }
    val ringAlpha = keyframe(p, Linear, 0f to 0f, 0.45f to 0f, 0.55f to 1f, 0.75f to 0f, 1f to 0f)
    val ringScale = keyframe(p, Linear, 0f to 0.6f, 0.45f to 0.6f, 0.55f to 1.3f, 0.75f to 1.8f, 1f to 1.8f)
    if (ringAlpha > 0f) drawCircle(c.copy(alpha = ringAlpha), 12f * ringScale, Offset(36f, 36f), style = Stroke(2f))
}

private fun DrawScope.wishList(
    p: Float,
    shapes: MarkShapes,
) {
    val c = GameType.WishList.color
    wishCard(-8f, -4f) { rect ->
        drawRoundRect(Color(0xFF16281F), rect.topLeft, rect.size, CornerRadius(9f))
        drawRoundRect(c.copy(alpha = 0.7f), rect.topLeft, rect.size, CornerRadius(9f), Stroke(2f))
    }
    wishCard(5f, 3f) { rect ->
        drawRoundRect(Color(0xFF16281F), rect.topLeft, rect.size, CornerRadius(9f))
        drawRoundRect(c.copy(alpha = 0.7f), rect.topLeft, rect.size, CornerRadius(9f), Stroke(2f))
    }
    // The top card leaves to the right, then a new one rises from below.
    val x = keyframe(p, Standard, 0f to 0f, 0.35f to 0f, 0.6f to 34f, 0.61f to 0f, 1f to 0f)
    val y = keyframe(p, Standard, 0f to 0f, 0.35f to 0f, 0.6f to -6f, 0.61f to 12f, 0.8f to 0f, 1f to 0f)
    val turn = keyframe(p, Standard, 0f to 0f, 0.35f to 0f, 0.6f to 18f, 0.61f to 0f, 1f to 0f)
    val alpha = keyframe(p, Standard, 0f to 1f, 0.35f to 1f, 0.6f to 0f, 0.61f to 0f, 0.8f to 1f, 1f to 1f)
    translate(x, y) {
        rotate(turn, Offset(36f, 37f)) {
            drawRoundRect(c, Offset(16f, 12f), Size(40f, 50f), CornerRadius(9f), alpha = alpha)
            translate(28f, 30f) { drawPath(shapes.heart, Color(0xFF062B1E), alpha = alpha) }
        }
    }
}

private fun DrawScope.wishCard(
    turn: Float,
    x: Float,
    draw: DrawScope.(Rect) -> Unit,
) = rotate(turn, Offset(36f, 37f)) { translate(x, 0f) { draw(Rect(Offset(17f, 13f), Size(38f, 48f))) } }

private fun DrawScope.growTogether(
    p: Float,
    shapes: MarkShapes,
) {
    val c = GameType.GrowTogether.color
    drawRoundRect(Color.White.copy(alpha = 0.14f), Offset(8f, 60f), Size(56f, 3f), CornerRadius(2f))
    val spring = GameMotion.spring
    listOf(14f to 22f, 31f to 38f, 48f to 28f).forEachIndexed { i, (left, height) ->
        val at = (p - i * 0.083f + 1f) % 1f
        val grow = keyframe(at, spring, 0f to 0.12f, 0.08f to 0.12f, 0.35f to 1f, 0.85f to 1f, 1f to 0.12f)
        val h = height * grow
        drawRoundRect(
            // anchored to the bar at full height
            shapes.brush(left) { Brush.verticalGradient(listOf(c, Color(0xFFC2410C)), 60f - height, 60f) },
            Offset(left, 60f - h),
            Size(10f, h),
            CornerRadius(4f),
        )
    }
    val leaf = keyframe(p, spring, 0f to 0f, 0.3f to 0f, 0.5f to 1f, 0.85f to 1f, 1f to 0f)
    if (leaf > 0f) {
        translate(38f, 12f) {
            rotate(-30f * (1f - leaf), Offset(0f, 10f)) {
                scale(leaf, leaf, Offset(0f, 10f)) { drawPath(shapes.leaf, Color(0xFF34D399)) }
            }
        }
    }
}
