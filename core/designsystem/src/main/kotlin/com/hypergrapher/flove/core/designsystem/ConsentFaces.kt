package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** What one of us said. */
enum class ConsentAnswer {
    /** Has not been asked, or said no: both look the same, nobody is told on. */
    Open,
    Waiting,
    Yes,
    Paused,
}

@Immutable
data class ConsentPerson(
    val name: String,
    val answer: ConsentAnswer,
    /** The pill under the name: "Said yes", "Asked 2 h ago". */
    val status: String,
    val image: AvatarImage? = null,
    /** The letter of an avatar without a photo; the caption may be "You". */
    val initial: String = name.take(1),
)

/**
 * "Only when you both say yes" (mockup `16-location.html` `.consent`): the two of us with a lock between us. Every yes
 * sends light towards the lock, and it opens only when both have arrived. A pause leaves it open and dims that side.
 */
@Composable
fun ConsentFaces(
    me: ConsentPerson,
    partner: ConsentPerson,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val c = FloveTheme.colors
    val open = me.answer.saidYes && partner.answer.saidYes
    var visible by remember { mutableStateOf(false) }
    val motion = rememberAnimationsEnabled() && animate
    val travel = rememberLoop(FloveMotion.PULSE, motion && visible, rest = REST)
    var bursts by remember { mutableIntStateOf(0) }
    var wasOpen by remember { mutableStateOf(open) }
    LaunchedEffect(open) {
        if (open && !wasOpen) bursts++
        wasOpen = open
    }
    Box(modifier.fillMaxWidth().onVisible { visible = it }, contentAlignment = Alignment.Center) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1),
            verticalAlignment = Alignment.Top,
        ) {
            Person(me, AvatarTone.Me, motion, Modifier.weight(1f))
            Row(
                Modifier.padding(top = FloveTheme.spacing.s4),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(LinkGap),
            ) {
                Dots(me.answer, towardsEnd = true, motion) { travel.floatValue }
                LockMark(
                    open,
                    paused = me.answer == ConsentAnswer.Paused || partner.answer == ConsentAnswer.Paused,
                    motion,
                )
                Dots(partner.answer, towardsEnd = false, motion) { travel.floatValue }
            }
            Person(partner, AvatarTone.Partner, motion, Modifier.weight(1f))
        }
        HeartBurst(bursts, radius = FloveTheme.sizes.sceneSmall)
    }
}

private val ConsentAnswer.saidYes get() = this == ConsentAnswer.Yes || this == ConsentAnswer.Paused

@Composable
private fun Person(
    person: ConsentPerson,
    tone: AvatarTone,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val ring by animateColorAsState(
        when (person.answer) {
            ConsentAnswer.Yes -> c.mint
            ConsentAnswer.Paused, ConsentAnswer.Waiting -> c.amber
            ConsentAnswer.Open -> Color.Transparent
        },
        tween(if (animate) FloveMotion.SLOW else 0),
        label = "ring",
    )
    val glow = if (tone == AvatarTone.Me) c.violet else c.rose
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        Box(
            Modifier
                .drawBehind {
                    val far = size.width * 0.8f
                    drawCircle(
                        Brush.radialGradient(listOf(glow.copy(alpha = 0.4f), Color.Transparent), center, far),
                        far,
                    )
                    drawCircle(ring, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
                }.padding(RingRoom),
        ) { Avatar(person.initial, size = AvatarSize.Lg, tone = tone, image = person.image) }
        Text(
            person.name,
            style = FloveTheme.type.label,
            color = c.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        AnimatedContent(
            person.answer to person.status,
            transitionSpec = {
                if (animate) {
                    (fadeIn() + scaleIn(initialScale = 0.85f)) togetherWith fadeOut()
                } else {
                    EnterTransition.None togetherWith ExitTransition.None
                }
            },
            label = "status",
        ) { (answer, status) -> StatusPill(answer, status) }
    }
}

/** Like [FlovePill], but it may take two lines: German needs them on a small phone. */
@Composable
private fun StatusPill(
    answer: ConsentAnswer,
    text: String,
) {
    val c = FloveTheme.colors
    val (color: Color, content: Color, icon: ImageVector?) =
        when (answer) {
            ConsentAnswer.Yes -> Triple(c.mint, c.mintText, FloveIcons.Check)
            ConsentAnswer.Waiting -> Triple(c.amber, c.amberText, FloveIcons.Hourglass)
            ConsentAnswer.Paused -> Triple(c.amber, c.amberText, FloveIcons.Pause)
            ConsentAnswer.Open -> Triple(c.text3, c.text2, null)
        }
    val shape = RoundedCornerShape(FloveTheme.radii.lg)
    Row(
        Modifier
            .heightIn(min = PillHeight)
            .background(color.copy(alpha = 0.14f), shape)
            .border(1.dp, color.copy(alpha = 0.38f), shape)
            .padding(horizontal = FloveTheme.spacing.s2, vertical = FloveTheme.spacing.s1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(FloveTheme.spacing.s3), tint = content)
        Text(text, style = FloveTheme.type.mood, color = content, textAlign = TextAlign.Center)
    }
}

/** The way from a face to the lock. Light runs along it only from somebody who said yes. */
@Composable
private fun Dots(
    answer: ConsentAnswer,
    towardsEnd: Boolean,
    animate: Boolean,
    phase: () -> Float,
) {
    val c = FloveTheme.colors
    val lit by animateColorAsState(
        when (answer) {
            ConsentAnswer.Yes -> c.mint
            ConsentAnswer.Paused -> c.amber.copy(alpha = 0.5f)
            else -> c.line2
        },
        tween(if (animate) FloveMotion.SLOW else 0),
        label = "dots",
    )
    Canvas(Modifier.size(DotsWidth, DotsHeight)) {
        repeat(DOTS) { i ->
            val order = if (towardsEnd) i else DOTS - 1 - i
            // each dot swells as the light passes it
            val near = if (answer == ConsentAnswer.Yes) wave(phase() * (DOTS + 1.5f) - order - 0.5f) else 0f
            val x = size.width * (i + 0.5f) / DOTS
            val at = Offset(x, size.height / 2)
            if (near > 0f) {
                val glow = 9.dp.toPx() * near
                drawCircle(Brush.radialGradient(listOf(lit.copy(alpha = 0.55f), Color.Transparent), at, glow), glow, at)
            }
            drawCircle(lit, (2.6f + 1.4f * near).dp.toPx(), at)
        }
    }
}

/** 1 when the light is on the dot, 0 when it is a dot away. */
private fun wave(distance: Float): Float = (1f - kotlin.math.abs(distance)).coerceIn(0f, 1f)

@Composable
private fun LockMark(
    open: Boolean,
    paused: Boolean,
    animate: Boolean,
) {
    val c = FloveTheme.colors
    val opened by animateFloatAsState(
        if (open) 1f else 0f,
        if (animate) spring(dampingRatio = 0.42f, stiffness = 170f) else snap(),
        label = "lock",
    )
    val target =
        when {
            open && paused -> c.amber
            open -> c.mint
            else -> c.text3
        }
    val color by animateColorAsState(target, tween(if (animate) FloveMotion.SLOW else 0), label = "lockColor")
    Canvas(Modifier.size(LockSize)) {
        val reach = size.width * 0.85f
        val shine = opened.coerceIn(0f, 1f)
        drawCircle(
            Brush.radialGradient(listOf(color.copy(alpha = 0.45f * shine), Color.Transparent), center, reach),
            reach,
        )
        drawCircle(c.card2)
        drawCircle(color.copy(alpha = 0.14f + 0.06f * shine))
        drawCircle(color.copy(alpha = 0.55f), size.width / 2 - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
        lock(color, opened)
    }
}

/** A padlock whose shackle jumps up and swings to the side as it opens. */
private fun DrawScope.lock(
    color: Color,
    opened: Float,
) {
    val u = size.width / LOCK_UNITS
    val stroke = Stroke(2.1f * u, cap = StrokeCap.Round)
    val body = Offset(center.x - 7f * u, center.y - 1f * u)
    drawRoundRect(color, body, Size(14f * u, 10f * u), CornerRadius(3f * u))
    drawCircle(Color.Black.copy(alpha = 0.45f), 1.5f * u, Offset(center.x, center.y + 4f * u))
    val foot = Offset(center.x + 4.2f * u, body.y)
    rotate(24f * opened, foot) {
        val up = 2.4f * u * opened
        val shackle =
            Path().apply {
                moveTo(center.x - 4.2f * u, body.y + 0.5f * u - up * 1.2f)
                lineTo(center.x - 4.2f * u, body.y - 3f * u - up)
                cubicTo(
                    center.x - 4.2f * u,
                    body.y - 8.4f * u - up,
                    center.x + 4.2f * u,
                    body.y - 8.4f * u - up,
                    center.x + 4.2f * u,
                    body.y - 3f * u - up,
                )
                lineTo(center.x + 4.2f * u, body.y + 0.5f * u)
            }
        drawPath(shackle, color, style = stroke)
    }
}

private const val DOTS = 3
private const val REST = 0.45f
private const val LOCK_UNITS = 36f
private val LinkGap = 2.dp
private val RingRoom = 5.dp
private val PillHeight = 24.dp
private val DotsWidth = 26.dp
private val DotsHeight = 20.dp
private val LockSize = 38.dp
