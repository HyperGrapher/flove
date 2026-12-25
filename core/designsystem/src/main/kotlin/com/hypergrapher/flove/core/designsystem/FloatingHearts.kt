package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

private const val FLIGHT = 7000
private const val EDGE = 0.18f

/** Where a heart starts (0 to 1 across), how big it is in dp, when it starts and which of the colours it has. */
private class Flying(
    val x: Float,
    val size: Float,
    val shift: Float,
    val rose: Boolean,
)

private val hearts =
    listOf(
        Flying(0.09f, 22f, 0.02f, true),
        Flying(0.22f, 14f, 0.58f, true),
        Flying(0.78f, 26f, 0.36f, true),
        Flying(0.67f, 13f, 0.80f, false),
        Flying(0.90f, 18f, 0.14f, false),
        Flying(0.36f, 11f, 0.90f, false),
    )

/** Hearts that rise slowly through the whole area and fade at both ends (mockup `.fly`). Still like every loop. */
@Composable
fun FloatingHearts(
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    var visible by remember { mutableStateOf(false) }
    val loop = rememberLoop(FLIGHT, running = animate && visible && rememberAnimationsEnabled(), rest = 0.3f)
    val c = FloveTheme.colors
    val ink = remember(c) { SceneInk(c) }
    Canvas(modifier.onVisible { visible = it }) {
        val dp = 1.dp.toPx()
        hearts.forEach { heart ->
            val at = (loop.floatValue + heart.shift) % 1f
            val seen = minOf(at / EDGE, (1f - at) / EDGE, 1f)
            val sway = 8f * dp * sin((at * 2 + heart.shift) * 2 * PI).toFloat()
            val color: Color = if (heart.rose) c.rose else c.violet2
            with(ink) {
                heart(
                    Offset(size.width * heart.x + sway, size.height * (1f - at)),
                    heart.size * dp,
                    color.copy(alpha = 0.75f * seen),
                )
            }
        }
    }
}
