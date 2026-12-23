package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AngledGradient
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.onVisible
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.rememberLoop
import com.hypergrapher.flove.core.model.games.GameType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * I am done, the partner still plays (mockup `.orbit2`): both of us circle the type's mark once every eight seconds,
 * on two dashed paths that pulse. Decorative; the text under it says what is going on.
 */
@Composable
fun WaitingOrbit(
    type: GameType,
    faces: CoupleFaces,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
) = WaitingOrbit(type.color, faces, modifier, size) { TypeMark(type, size = size / 3) }

/** The same orbit around anything: the weekly check-in has its own picture in the middle. */
@Composable
fun WaitingOrbit(
    color: Color,
    faces: CoupleFaces,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
    core: @Composable () -> Unit,
) {
    val c = FloveTheme.colors
    var visible by remember { mutableStateOf(false) }
    val phase = rememberLoop(GameMotion.ORBIT, visible && rememberAnimationsEnabled(), rest = ORBIT_REST)
    Box(
        modifier.size(size).onVisible { visible = it }.clearAndSetSemantics {}.drawBehind {
            val p = phase.floatValue
            val outer = this.size.minDimension * 0.4f
            val pulse = 0.5f + 0.5f * sin(p * 4 * PI).toFloat()
            drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = 0.30f), color.copy(alpha = 0f)), center, outer * 0.75f),
                outer * 0.75f,
            )
            // A soft trail behind each of us shows the direction.
            rotate(p * TURN) {
                drawCircle(
                    Brush.sweepGradient(
                        0f to c.violet2.copy(alpha = 0.55f),
                        0.02f to c.roseIcon.copy(alpha = 0f),
                        0.3f to c.roseIcon.copy(alpha = 0f),
                        0.499f to c.roseIcon.copy(alpha = 0.55f),
                        0.5f to c.violet2.copy(alpha = 0f),
                        0.75f to c.violet2.copy(alpha = 0f),
                        1f to c.violet2.copy(alpha = 0.55f),
                    ),
                    outer,
                    style = Stroke(3.dp.toPx()),
                )
            }
            val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 6.dp.toPx()))
            drawCircle(c.line2, outer, style = Stroke(1.dp.toPx(), pathEffect = dash))
            rotate(-p * TURN) {
                drawCircle(
                    color.copy(alpha = 0.25f + 0.35f * pulse),
                    outer * 0.68f,
                    style = Stroke(1.dp.toPx(), pathEffect = dash),
                )
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        core()
        MyFace(faces, AvatarSize.Lg, Modifier.orbit(size) { phase.floatValue })
        PartnerFace(faces, AvatarSize.Lg, Modifier.orbit(size) { phase.floatValue + 0.5f })
    }
}

private const val TURN = 360f
private const val ORBIT_REST = 0.42f

private fun Modifier.orbit(
    size: Dp,
    at: () -> Float,
): Modifier =
    graphicsLayer {
        val angle = at() * 2 * PI
        val radius = size.toPx() * 0.4f
        translationX = (cos(angle) * radius).toFloat()
        translationY = (sin(angle) * radius).toFloat()
    }

/** My answers, face down and locked, one per prompt up to [max]. */
@Composable
fun SealedStack(
    count: Int,
    modifier: Modifier = Modifier,
    max: Int = 8,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(9.dp)
    Row(modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy((-14).dp)) {
        repeat(count.coerceAtMost(max)) { i ->
            Box(
                Modifier
                    .cardIn(i)
                    .offset(y = if (i % 2 == 0) 0.dp else (-3).dp)
                    .graphicsLayer { rotationZ = if (i % 2 == 0) -6f else 5f }
                    .size(34.dp, 46.dp)
                    .clip(shape)
                    .background(AngledGradient(160f, listOf(0f to GameColors.envelopeViolet, 1f to c.card)))
                    .border(1.dp, c.violetLine, shape),
                contentAlignment = Alignment.Center,
            ) { Icon(FloveIcons.Lock, null, Modifier.size(13.dp), tint = c.violetText) }
        }
    }
}
