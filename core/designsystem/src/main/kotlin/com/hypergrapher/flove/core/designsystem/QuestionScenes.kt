@file:Suppress("MagicNumber") // drawings: places on a 100-unit square

package com.hypergrapher.flove.core.designsystem

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.hypergrapher.flove.core.model.QuestionKind

private const val LINE = 1.7f
private val TARGET_RINGS = listOf(34f, 24f, 14f)
private val CROWN_TIPS = listOf(Offset(18f, 32f), Offset(50f, 21f), Offset(82f, 32f))

/** The shapes and gradients of these scenes, made on first use and kept by their [SceneInk] (review M19 M1). */
internal class QuestionSceneInk(
    ink: SceneInk,
) {
    private val c = ink.c
    val guessHalo by lazy { ink.haloBrush(QuestionKind.Guess.color, Offset(48f, 54f), 48f, 0.42f) }
    val pickHalo by lazy { ink.haloBrush(QuestionKind.PickOne.color, Offset(60f, 52f), 46f, 0.40f) }
    val yesNoHalo by lazy { ink.haloBrush(QuestionKind.YesNo.color, Offset(50f, 54f), 50f, 0.36f) }
    val writeHalo by lazy { ink.haloBrush(QuestionKind.Write.color, Offset(50f, 54f), 48f, 0.36f) }
    val crownHalo by lazy { ink.haloBrush(c.amber, Offset(50f, 54f), 50f, 0.40f) }
    val pickBack by lazy { ink.paperBrush(Offset(13f, 34f), Size(36f, 48f), c.nightViolet) }
    val pickFront by lazy { ink.paperBrush(Offset(46f, 22f), Size(40f, 54f), c.nightRose) }
    val pickDot by lazy {
        Brush.linearGradient(listOf(c.roseIcon, QuestionKind.PickOne.color), Offset(56f, 32f), Offset(76f, 52f))
    }
    val writePaper by lazy {
        ink.paperBrush(
            Offset(18f, 22f),
            Size(52f, 64f),
            QuestionKind.Write.color
                .copy(alpha = 0.22f)
                .over(c.card),
        )
    }
    val penBody by lazy { Brush.verticalGradient(listOf(c.violet2, QuestionKind.Write.color), -44f, -10f) }
    val crownFill by lazy { Brush.verticalGradient(listOf(c.amber, c.peach, c.rose), 24f, 84f) }
    val pickTick by lazy {
        Path().apply {
            moveTo(61f, 42.5f)
            lineTo(65f, 46.5f)
            lineTo(71.5f, 38.5f)
        }
    }
    val seesawFoot by lazy {
        Path().apply {
            moveTo(50f, 66f)
            lineTo(60f, 86f)
            lineTo(40f, 86f)
            close()
        }
    }
    val yesTick by lazy {
        Path().apply {
            moveTo(18f, 47.5f)
            lineTo(23.5f, 53f)
            lineTo(32.5f, 41.5f)
        }
    }

    /** The pen's point, at the origin. */
    val nib by lazy {
        Path().apply {
            moveTo(0f, 0f)
            lineTo(-4.5f, -10f)
            lineTo(4.5f, -10f)
            close()
        }
    }
    val crown by lazy {
        Path().apply {
            moveTo(18f, 34f)
            lineTo(35f, 50f)
            lineTo(50f, 24f)
            lineTo(65f, 50f)
            lineTo(82f, 34f)
            lineTo(75f, 76f)
            lineTo(25f, 76f)
            close()
        }
    }
}

/** The four kinds of daily questions, each in its own tone. */
internal fun DrawScope.questionScene(
    ink: SceneInk,
    scene: Scene,
    p: Float,
) = when (scene) {
    Scene.Guess -> guess(ink, p)
    Scene.PickOne -> pickOne(ink, p)
    Scene.YesNo -> yesNo(ink, p)
    else -> write(ink, p)
}

private fun DrawScope.guess(
    ink: SceneInk,
    p: Float,
) = with(ink) {
    val tone = QuestionKind.Guess.color
    val lift = breath(p)
    val center = Offset(48f, 54f)
    halo(questionInk.guessHalo, center, 48f)
    // a ring of light goes out from the middle once per breath
    drawCircle(tone.copy(alpha = 0.35f * (1f - p)), 14f + 30f * p, center, style = Stroke(1.2f))
    TARGET_RINGS.forEachIndexed { i, r ->
        drawCircle(tone.copy(alpha = 0.10f + 0.08f * i), r, center)
        drawCircle(tone.copy(alpha = 0.55f + 0.2f * i), r, center, style = Stroke(LINE))
    }
    // the arrow comes in from the top end and stops in the heart
    val pull = 4f * lift
    translate(pull, -pull) {
        stroke(c.text, Offset(54f, 48f), Offset(82f, 20f), 2.4f)
        stroke(c.roseIcon, Offset(76f, 26f), Offset(77f, 15f), 2.4f)
        stroke(c.roseIcon, Offset(76f, 26f), Offset(87f, 25f), 2.4f)
        stroke(c.roseIcon, Offset(82f, 20f), Offset(83f, 10f), 2.4f)
        stroke(c.roseIcon, Offset(82f, 20f), Offset(92f, 19f), 2.4f)
    }
    scale(1f + 0.08f * lift, 1f + 0.08f * lift, center) { heart(center, 17f, c.rose) }
    sparkle(Offset(16f, 20f), 9f, tone, 0.35f + 0.65f * lift)
}

private fun DrawScope.pickOne(
    ink: SceneInk,
    p: Float,
) = with(ink) {
    val tone = QuestionKind.PickOne.color
    val lift = breath(p)
    halo(questionInk.pickHalo, Offset(60f, 52f), 46f)
    rotate(-8f, Offset(32f, 58f)) {
        sheet(Offset(13f, 34f), Size(36f, 48f), questionInk.pickBack, c.violet2.copy(alpha = 0.75f), 8f)
        drawCircle(c.violet2.copy(alpha = 0.7f), 6f, Offset(31f, 51f), style = Stroke(LINE))
        stroke(c.violet2.copy(alpha = 0.4f), Offset(22f, 69f), Offset(40f, 69f))
    }
    translate(top = -5f * lift) {
        rotate(7f, Offset(66f, 50f)) {
            sheet(Offset(46f, 22f), Size(40f, 54f), questionInk.pickFront, c.roseIcon, 9f)
            drawCircle(questionInk.pickDot, 10f, Offset(66f, 42f))
            drawPath(questionInk.pickTick, c.text, style = Stroke(2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            stroke(c.roseIcon.copy(alpha = 0.6f), Offset(55f, 61f), Offset(77f, 61f))
            stroke(c.roseIcon.copy(alpha = 0.35f), Offset(55f, 68f), Offset(68f, 68f))
        }
    }
    sparkle(Offset(38f, 17f), 9f, c.roseIcon, 0.35f + 0.65f * lift)
    sparkle(Offset(92f, 84f), 7f, c.violet2, 1f - 0.6f * lift)
}

private fun DrawScope.yesNo(
    ink: SceneInk,
    p: Float,
) = with(ink) {
    val tone = QuestionKind.YesNo.color
    val lift = breath(p)
    halo(questionInk.yesNoHalo, Offset(50f, 54f), 50f)
    drawPath(questionInk.seesawFoot, tone.copy(alpha = 0.25f))
    drawPath(questionInk.seesawFoot, tone, style = Stroke(LINE, join = StrokeJoin.Round))
    rotate(-9f + 18f * lift, Offset(50f, 65f)) {
        stroke(tone, Offset(12f, 65f), Offset(88f, 65f), 3f)
        val yes = Offset(25f, 47f)
        drawCircle(c.mint.copy(alpha = 0.22f), 16f, yes)
        drawCircle(c.mint, 16f, yes, style = Stroke(LINE))
        drawPath(questionInk.yesTick, c.mint, style = Stroke(3.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val no = Offset(75f, 47f)
        drawCircle(c.rose.copy(alpha = 0.22f), 16f, no)
        drawCircle(c.roseIcon, 16f, no, style = Stroke(LINE))
        stroke(c.roseIcon, Offset(no.x - 5.5f, no.y - 5.5f), Offset(no.x + 5.5f, no.y + 5.5f), 3.4f)
        stroke(c.roseIcon, Offset(no.x + 5.5f, no.y - 5.5f), Offset(no.x - 5.5f, no.y + 5.5f), 3.4f)
    }
    sparkle(Offset(50f, 20f), 9f, tone, 0.35f + 0.65f * lift)
}

private fun DrawScope.write(
    ink: SceneInk,
    p: Float,
) = with(ink) {
    val tone = QuestionKind.Write.color
    val lift = breath(p)
    halo(questionInk.writeHalo, Offset(50f, 54f), 48f)
    rotate(-6f, Offset(46f, 54f)) {
        sheet(Offset(18f, 22f), Size(52f, 64f), questionInk.writePaper, tone, 9f)
        stroke(tone.copy(alpha = 0.55f), Offset(28f, 38f), Offset(60f, 38f))
        stroke(tone.copy(alpha = 0.55f), Offset(28f, 48f), Offset(54f, 48f))
        heart(Offset(32f, 74f), 12f, c.rose)
        val tip = Offset(36f + 20f * lift, 60f)
        stroke(c.text, Offset(28f, 60f), tip, 2.6f)
        // the pen stands on the end of its line
        rotate(38f, tip) {
            // drawn at the origin and carried to the tip, so the shapes are made once (review M19 M1)
            translate(tip.x, tip.y) {
                drawPath(questionInk.nib, c.peach)
                drawRoundRect(questionInk.penBody, Offset(-4.5f, -44f), Size(9f, 34f), CornerRadius(3f))
            }
        }
    }
    sparkle(Offset(86f, 78f), 9f, tone, 1f - 0.65f * lift)
}

/** The crown of Premium: warm gold, a heart for the big gem. */
internal fun DrawScope.crown(
    ink: SceneInk,
    p: Float,
) = with(ink) {
    val lift = breath(p)
    halo(questionInk.crownHalo, Offset(50f, 54f), 50f)
    translate(top = -3f * lift) {
        drawPath(questionInk.crown, questionInk.crownFill)
        drawPath(questionInk.crown, c.text.copy(alpha = 0.55f), style = Stroke(LINE, join = StrokeJoin.Round))
        CROWN_TIPS.forEach {
            drawCircle(c.amber, 5f, it)
            drawCircle(c.text.copy(alpha = 0.7f), 1.6f, it - Offset(1.4f, 1.4f))
        }
        drawRoundRect(c.peach, Offset(24f, 78f), Size(52f, 7f), CornerRadius(3.5f))
        heart(Offset(50f, 61f), 19f, c.rose)
        heart(Offset(47f, 58f), 5f, c.text, 0.5f)
    }
    sparkle(Offset(88f, 16f), 10f, c.amber, 0.3f + 0.7f * lift)
    sparkle(Offset(12f, 60f), 7f, c.peach, 1f - 0.7f * lift)
}
