package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp

private val CardEdgeWidth = 3.dp

/** Thin coloured stripe down the left edge of a card, the marker for a Needs-you row. Use inside a card's content. */
@Composable
fun BoxScope.CardEdge(
    brush: Brush,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .align(Alignment.CenterStart)
            .width(CardEdgeWidth)
            .fillMaxHeight()
            .background(brush),
    )
}

private const val NEEDS_YOU_TINT_ALPHA = 0.08f

/**
 * A row that waits for me (docs/design/05-feed.md §2): a faint rose tint fading to the right and the love gradient
 * edge down the full height of the row, drawn behind the content.
 */
@Composable
fun Modifier.needsYouRow(enabled: Boolean = true): Modifier {
    if (!enabled) return this
    val rose = FloveTheme.colors.rose
    val tint =
        androidx.compose.runtime.remember(rose) {
            Brush.horizontalGradient(
                listOf(rose.copy(alpha = NEEDS_YOU_TINT_ALPHA), androidx.compose.ui.graphics.Color.Transparent),
            )
        }
    val edge = FloveBrushes.love
    return drawBehind {
        drawRect(tint)
        drawRect(
            edge,
            size =
                androidx.compose.ui.geometry
                    .Size(CardEdgeWidth.toPx(), size.height),
        )
    }
}

/** The thin line that links the tiles of a timeline; give it the height with `Modifier.weight(1f)`. */
@Composable
fun TimelineRail(modifier: Modifier = Modifier) {
    val c = FloveTheme.colors
    Box(
        modifier
            .width(2.dp)
            .background(Brush.verticalGradient(listOf(c.line2, androidx.compose.ui.graphics.Color.Transparent))),
    )
}
