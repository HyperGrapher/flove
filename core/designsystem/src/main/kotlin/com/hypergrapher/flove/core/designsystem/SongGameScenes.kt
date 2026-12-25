package com.hypergrapher.flove.core.designsystem

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import com.hypergrapher.flove.core.model.ActivityType

private const val DECK_TO_SCENE = 100f / 120f
private const val WHOLE_TURN = 360f

/** The moment a scene shows while it stands still; the question is nearly upright then. */
private const val UPRIGHT = 0.22f

/** "Guess the song" (M21E): the record player with a question on the label. */
internal fun DrawScope.mysteryRecord(
    ink: SceneInk,
    p: Float,
) = scale(DECK_TO_SCENE, DECK_TO_SCENE, Offset.Zero) {
    with(ink.record) { deck((p - UPRIGHT) * WHOLE_TURN, RecordLabel.Question) }
}

@Suppress("MagicNumber") // a drawing: places on a 100-unit square
internal class WhoInk(
    ink: SceneInk,
) {
    private val c = ink.c
    val cover: Path = Path().apply { addRoundRect(RoundRect(Rect(27f, 8f, 73f, 54f), CornerRadius(10f))) }
    val sky = Brush.linearGradient(listOf(Color(0xFF99F6E4), Color(0xFF0E7490)), Offset(27f, 8f), Offset(60f, 54f))
    val wave: Path =
        PathParser().parsePathString("M7 0C13 -9 20 -9 27 0S40 9 47 0S60 -9 67 0S80 9 87 0S100 -9 107 0").toPath()
    val deep = Color(0xFF083344)
    val mine = Brush.linearGradient(listOf(c.violet2, c.violet), Offset(18f, 66f), Offset(42f, 92f))
    val theirs = Brush.linearGradient(listOf(c.roseIcon, c.rose), Offset(58f, 66f), Offset(82f, 92f))
}

/** "Who sent it?" (M21E): waves move on the cover, and the green ring can't decide between the two faces. */
@Suppress("MagicNumber")
internal fun DrawScope.whoSent(
    ink: SceneInk,
    p: Float,
) = with(ink) {
    val who = whoInk
    val lift = breath(p)
    halo(c.mint, Offset(50f, 40f), 50f, 0.3f)
    translate(0f, 1.5f - 3f * lift) {
        rotate(-3f + 2f * lift, Offset(50f, 31f)) {
            drawPath(who.cover, who.sky)
            clipPath(who.cover) {
                listOf(20f to who.deep, 32f to Color.White, 44f to who.deep).forEach { (y, color) ->
                    translate(-40f * p, y) { drawPath(who.wave, color, style = Stroke(5f, cap = StrokeCap.Round)) }
                }
            }
        }
    }
    // stays with each face for a while and crosses quickly
    val near = ((breath(p, 0.25f) - 0.5f) * 2.4f + 0.5f).coerceIn(0f, 1f)
    val left = Offset(33f, 78f)
    val right = Offset(67f, 78f)
    face(this, left, 1f - near, who.mine)
    face(this, right, near, who.theirs)
    val at = Offset(left.x + (right.x - left.x) * near, left.y - 6f * breath(near * 0.5f, 0f) * (1f - near) * 4f)
    drawCircle(ActivityType.Music.color, 16.5f, at, style = Stroke(2.2f))
}

private fun DrawScope.face(
    ink: SceneInk,
    at: Offset,
    chosen: Float,
    fill: Brush,
) = with(ink) {
    drawCircle(fill, 13f, at, alpha = 0.5f + 0.5f * chosen)
    heart(at, 12f, Color.White, 0.5f + 0.5f * chosen)
}
