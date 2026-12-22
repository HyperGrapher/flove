package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.mix

/** Where a type sits between light and deep: a coloured stretch on a thin track (mockup `.depthbar`). */
@Composable
fun DepthBar(
    range: ClosedFloatingPointRange<Float>,
    color: Color,
    lightLabel: String,
    deepLabel: String,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val end = color.mix(0.3f, c.rose)
    Column(modifier) {
        Box(
            Modifier.fillMaxWidth().height(5.dp).drawBehind {
                val round = CornerRadius(3.dp.toPx())
                drawRoundRect(Color.White.copy(alpha = 0.07f), cornerRadius = round)
                val left = size.width * range.start
                val width = size.width * (range.endInclusive - range.start)
                drawRoundRect(
                    Brush.horizontalGradient(listOf(color, end), left, left + width),
                    Offset(left, 0f),
                    Size(width, size.height),
                    round,
                )
            },
        )
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(lightLabel, style = FloveTheme.type.tiny, color = c.text3, maxLines = 1)
            Text(deepLabel, style = FloveTheme.type.tiny, color = c.text3, maxLines = 1)
        }
    }
}

/** One to three dots for the depth of a prompt or a comfort level. Decorative: the caller names the depth in words. */
@Composable
fun DepthDots(
    depth: Int,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 5.dp,
    max: Int = 3,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(max) { i ->
            Box(Modifier.size(size).background(if (i < depth) color else Color.White.copy(alpha = 0.18f), CircleShape))
        }
    }
}
