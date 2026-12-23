package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** A small dot that sends out a ring while something is live (mockup `17-map.html` `.live .dot`). */
@Composable
fun LiveDot(
    color: Color,
    modifier: Modifier = Modifier,
    pulsing: Boolean = true,
) {
    var visible by remember { mutableStateOf(false) }
    val loop = rememberLoop(FloveMotion.PULSE, pulsing && visible && rememberAnimationsEnabled(), rest = 0f)
    Canvas(modifier.size(8.dp).onVisible { visible = it }) {
        if (pulsing) {
            val out = FloveMotion.easeOut.transform(loop.floatValue)
            drawCircle(color.copy(alpha = 0.6f * (1f - out)), size.width / 2 + 7.dp.toPx() * out)
        }
        drawCircle(color)
    }
}
