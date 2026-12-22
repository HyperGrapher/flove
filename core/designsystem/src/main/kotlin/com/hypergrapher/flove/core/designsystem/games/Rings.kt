package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarImage
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Standard
import com.hypergrapher.flove.core.designsystem.over
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.model.games.GameType
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val FULL = 360f
private const val TOP = -90f

/** The two people of a couple as the games draw them: my avatar is violet, the partner's rose. */
@androidx.compose.runtime.Immutable
data class CoupleFaces(
    val myInitial: String,
    val partnerInitial: String,
    val myImage: AvatarImage? = null,
    val partnerImage: AvatarImage? = null,
)

@Composable
fun MyFace(
    faces: CoupleFaces,
    size: AvatarSize,
    modifier: Modifier = Modifier,
) = Avatar(faces.myInitial, modifier, size, AvatarTone.Me, image = faces.myImage)

@Composable
fun PartnerFace(
    faces: CoupleFaces,
    size: AvatarSize,
    modifier: Modifier = Modifier,
    online: Boolean = false,
) = Avatar(faces.partnerInitial, modifier, size, AvatarTone.Partner, online, faces.partnerImage)

private fun DrawScope.arc(
    color: Color,
    sweep: Float,
    radius: Float,
    stroke: Float,
) = drawArc(
    color = color,
    startAngle = TOP,
    sweepAngle = sweep,
    useCenter = false,
    topLeft = center - Offset(radius, radius),
    size = Size(radius * 2, radius * 2),
    style = Stroke(stroke, cap = StrokeCap.Round),
)

/**
 * How far both of us are in a round: the outer violet ring is mine, the inner rose one the partner's, with the type's
 * mark inside (mockup `.duo`). [description] is read instead of the drawing.
 */
@Composable
fun DuoProgressRing(
    type: GameType,
    mine: Float,
    partner: Float,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
) {
    val c = FloveTheme.colors
    val animate = rememberAnimationsEnabled()
    val spec = tween<Float>(if (animate) GameMotion.BAR else 0, easing = Standard)
    val outer by animateFloatAsState(mine.coerceIn(0f, 1f), spec, label = "mine")
    val inner by animateFloatAsState(partner.coerceIn(0f, 1f), spec, label = "partner")
    Box(
        modifier.size(size).clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val unit = this.size.minDimension / DUO_UNITS
            val stroke = 4f * unit
            arc(c.fillSoft, FULL, 23f * unit, stroke)
            arc(c.fillSoft, FULL, 17f * unit, stroke)
            if (outer > 0f) arc(c.violet2, FULL * outer, 23f * unit, stroke)
            if (inner > 0f) arc(c.rose, FULL * inner, 17f * unit, stroke)
        }
        TypeMark(type, size = size / 2)
    }
}

private const val DUO_UNITS = 52f

/**
 * The shared result (mockup `.sring`): the ring fills from rose to violet while the number counts up, both avatars at
 * its foot. The number is the couple's, never one person's.
 */
@Composable
fun SyncRing(
    count: Int,
    total: Int,
    label: String,
    faces: CoupleFaces,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = 170.dp,
) {
    val c = FloveTheme.colors
    val animate = rememberAnimationsEnabled()
    val target = if (total == 0) 0f else (count / total.toFloat()).coerceIn(0f, 1f)
    val ring = remember { Animatable(if (animate) 0f else target) }
    val number = remember { Animatable(if (animate) 0f else count.toFloat()) }
    LaunchedEffect(target, count) {
        launch { ring.animateTo(target, tween(if (animate) GameMotion.RING else 0, easing = GameMotion.easeOut)) }
        launch {
            number.animateTo(count.toFloat(), tween(if (animate) GameMotion.COUNT else 0, easing = GameMotion.easeOut))
        }
    }
    Box(modifier.clearAndSetSemantics { contentDescription = description }, contentAlignment = Alignment.TopCenter) {
        Box(Modifier.padding(bottom = 6.dp).size(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 14.dp.toPx() * (this.size.minDimension / 170.dp.toPx())
                val radius = this.size.minDimension / 2 - stroke / 2
                drawCircle(
                    Brush.radialGradient(listOf(c.violet.copy(alpha = 0.22f * ring.value), Color.Transparent)),
                    radius,
                )
                arc(Color.White.copy(alpha = 0.07f), FULL, radius, stroke)
                if (ring.value > 0f) {
                    drawArc(
                        // Rose at the top left, violet at the bottom right, like the love gradient.
                        brush =
                            Brush.linearGradient(
                                listOf(c.rose, c.violet),
                                Offset.Zero,
                                Offset(this.size.width, this.size.height),
                            ),
                        startAngle = TOP,
                        sweepAngle = FULL * ring.value,
                        useCenter = false,
                        topLeft = center - Offset(radius, radius),
                        size = Size(radius * 2, radius * 2),
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                    // A light at the tip leads the eye while the ring fills.
                    val tip = Math.toRadians((TOP + FULL * ring.value).toDouble())
                    drawCircle(
                        Color.White.copy(alpha = 0.9f),
                        stroke * 0.22f,
                        center + Offset((cos(tip) * radius).toFloat(), (sin(tip) * radius).toFloat()),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(number.value.roundToInt().toString(), style = FloveTheme.type.score, color = c.text)
                Text(label, style = FloveTheme.type.caption, color = c.text3)
            }
        }
        Row(Modifier.align(Alignment.BottomCenter)) {
            MyFace(faces, AvatarSize.Sm)
            PartnerFace(faces, AvatarSize.Sm, Modifier.offset(x = (-8).dp))
        }
    }
}

/** The ring that empties over a live round's five seconds. It only sets the pace: running out does nothing. */
@Composable
fun TimerRing(
    remaining: () -> Float,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
) {
    Canvas(modifier.size(size)) {
        val stroke = 3.dp.toPx()
        val radius = this.size.minDimension / 2 - stroke
        arc(Color.White.copy(alpha = 0.1f), FULL, radius, stroke)
        val left = remaining().coerceIn(0f, 1f)
        if (left > 0f) arc(color, FULL * left, radius, stroke)
    }
}
