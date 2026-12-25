package com.hypergrapher.flove.core.designsystem

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser

private const val LINE = 2.6f
private const val BAR = 4.2f

/** Half the height of each bar of the speech bubble. */
private val BARS = listOf(4.2f, 9f, 5.8f, 13f, 7.6f, 3.4f)

/** The shapes of the humming speech bubble, made once and kept by their [SceneInk]. */
internal class HumSceneInk(
    ink: SceneInk,
) {
    private val c = ink.c
    val bubble: Path =
        PathParser()
            .parsePathString(
                "M17 32Q17 20 29 20H71Q83 20 83 32V56Q83 68 71 68H50L35 82V68H29Q17 68 17 56Z",
            ).toPath()
    val body =
        Brush.linearGradient(
            listOf(c.rose.copy(alpha = 0.26f).over(c.card), c.card),
            Offset.Zero,
            Offset(83f, 82f),
        )
    val bars = Brush.verticalGradient(listOf(c.roseIcon, c.rose), 28f, 60f)
}

/** A speech bubble that hums: its bars rise and fall, and a heart hovers at its corner. "Hum it" (M21D). */
internal fun DrawScope.hum(
    ink: SceneInk,
    p: Float,
) = with(ink) {
    val lift = breath(p)
    halo(c.rose, Offset(50f, 48f), 48f, 0.34f)
    translate(0f, 1.5f - 3f * lift) {
        drawPath(humInk.bubble, humInk.body)
        drawPath(humInk.bubble, c.roseIcon, style = Stroke(LINE, join = StrokeJoin.Round))
        BARS.forEachIndexed { i, half ->
            // each bar at its own moment of the same breath, so the bubble seems to sing
            val high = half * (0.55f + 0.75f * breath(p * 3, i * 0.19f))
            drawRoundRect(
                humInk.bars,
                Offset(27.9f + i * 8f, 44f - high),
                Size(BAR, high * 2),
                CornerRadius(BAR / 2),
            )
        }
    }
    translate(0f, -4f * lift) {
        rotate(10f - 8f * lift, Offset(84f, 16f)) { heart(Offset(84f, 16f), 13f, c.violet2) }
    }
}
