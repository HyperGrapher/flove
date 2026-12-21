package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign

/**
 * One message of a thread (a question's, a letter's): mine in the love gradient on the right, the partner's on the card
 * tone on the left. Bubbles are at most six spacing-10 units wide, so long messages wrap.
 */
@Composable
fun ThreadBubble(
    text: String,
    mine: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = FloveTheme.colors
    val spacing = FloveTheme.spacing
    Row(modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Text(
            text,
            style = FloveTheme.type.body,
            color = if (mine) colors.onAccent else colors.text,
            textAlign = TextAlign.Start,
            modifier =
                Modifier
                    .widthIn(max = spacing.s10 * BUBBLE_WIDTH_UNITS)
                    .clip(RoundedCornerShape(FloveTheme.radii.lg))
                    .then(if (mine) Modifier.background(FloveBrushes.love) else Modifier.background(colors.card2))
                    .padding(horizontal = spacing.s4, vertical = spacing.s3),
        )
    }
}

private const val BUBBLE_WIDTH_UNITS = 6
