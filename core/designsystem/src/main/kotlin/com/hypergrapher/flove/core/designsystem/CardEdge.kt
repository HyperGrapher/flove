package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
