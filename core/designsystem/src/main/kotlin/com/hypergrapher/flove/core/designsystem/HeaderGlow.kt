package com.hypergrapher.flove.core.designsystem

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.unit.dp

private val GLOW_HEIGHT = 300.dp
private const val START_ALPHA = 0.28f
private const val END_ALPHA = 0.25f

/**
 * The light at the top of a page, as on the Us tab: [start] falls in from the top left and [end] from the top right,
 * under the status bar, and both are gone further down. Put it before the status bar padding; [scroll] moves the light
 * away with a page whose top bar stands still.
 */
fun Modifier.headerGlow(
    start: Color,
    end: Color,
    scroll: () -> Int = { 0 },
): Modifier =
    drawWithCache {
        val left = Glow(start.copy(alpha = START_ALPHA), 0.2f, 0f, 0.9f, 1f, end = 1f)
        val right = Glow(end.copy(alpha = END_ALPHA), 0.85f, 0f, 0.9f, 0.95f, end = 1f)
        val height = GLOW_HEIGHT.toPx()
        onDrawBehind {
            val gone = scroll().toFloat()
            if (gone < height) {
                inset(0f, -gone, 0f, size.height - height + gone) {
                    drawRect(left)
                    drawRect(right)
                }
            }
        }
    }
