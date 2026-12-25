package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.location.Together
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** How the two of us are joined on the page of "Listen together". */
enum class ListenLink {
    /** One of us isn't there: a faint line, and the other face is dim. */
    Apart,

    /** Both are here, but the song isn't on my phone. */
    OnlyThem,

    /** The other phone is on its way: dots of light run over to it. */
    Coming,

    /** Both hear the same: the line is a wave of sound. */
    Together,

    /** The same, with the song paused. */
    Paused,
}

/** Everything the drawing of the line needs, made once per size. */
private class SoundLine(
    private val from: Offset,
    private val to: Offset,
    private val colors: FloveColors,
    density: Float,
) {
    private val music = ActivityType.Music.color
    private val faint =
        Brush.horizontalGradient(listOf(colors.violet2, colors.roseIcon).map { it.copy(alpha = FAINT) }, from.x, to.x)
    private val sound = Brush.horizontalGradient(listOf(colors.violet2, music, colors.roseIcon), from.x, to.x)
    private val high = WAVE_HIGH * density
    private val thick = 2.4f * density
    private val dot = 3f * density
    private val path = Path()

    fun DrawScope.quiet() = drawLine(faint, from, to, thick, StrokeCap.Round)

    /** Three dots of light, one after the other, from me to my partner. */
    fun DrawScope.dots(phase: Float) {
        repeat(DOTS) { i ->
            val at = (phase + i / DOTS.toFloat()) % 1f
            val seen = minOf(at / EDGE, (1f - at) / EDGE, 1f)
            val color = lerp(colors.violet2, colors.roseIcon, at)
            drawCircle(color.copy(alpha = seen), dot, Offset(from.x + (to.x - from.x) * at, from.y))
        }
    }

    /** Two waves that run from both sides into the middle; [loud] 0 lays them flat. */
    fun DrawScope.waves(
        phase: Float,
        loud: Float,
    ) {
        wave(phase, loud, 1f, 1f)
        wave(phase, loud * SECOND_WAVE, -1f, SECOND_ALPHA)
    }

    private fun DrawScope.wave(
        phase: Float,
        loud: Float,
        side: Float,
        alpha: Float,
    ) {
        path.rewind()
        val length = to.x - from.x
        for (step in 0..STEPS) {
            val at = step / STEPS.toFloat()
            // flat at both faces and behind the mark, and the crests run towards the middle
            val swell = abs(sin(at * 2 * PI)).toFloat()
            val run = if (at < HALF) at else 1f - at
            val y = from.y + side * high * loud * swell * sin((run * CRESTS - phase) * 2 * PI).toFloat()
            if (step == 0) path.moveTo(from.x, y) else path.lineTo(from.x + length * at, y)
        }
        drawPath(path, sound, alpha, Stroke(thick, cap = StrokeCap.Round))
    }

    private companion object {
        const val FAINT = 0.4f
        const val WAVE_HIGH = 9f
        const val DOTS = 3
        const val EDGE = 0.2f
        const val STEPS = 60
        const val HALF = 0.5f
        const val CRESTS = 5f
        const val SECOND_WAVE = 0.6f
        const val SECOND_ALPHA = 0.45f
    }
}

private const val WAVE_LOOP = 1300
private const val DIM = 0.45f
private const val DIM_SCALE = 0.94f

/**
 * Both of us on the page of "Listen together" (mockup `17-listen.html`), joined by the song. While both hear it the
 * line between us is a wave, and the round mark in the middle has moving bars; else it has headphones.
 */
@Composable
fun ListenPair(
    my: HeroPerson,
    partner: HeroPerson,
    link: ListenLink,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val c = FloveTheme.colors
    var visible by remember { mutableStateOf(false) }
    val enabled = rememberAnimationsEnabled()
    val moving = link == ListenLink.Together || link == ListenLink.Coming
    val phase = rememberLoop(WAVE_LOOP, animate && visible && moving, rest = 0.3f)
    val loud by animateFloatAsState(
        if (link == ListenLink.Together) 1f else 0f,
        tween(if (enabled) FloveMotion.MEDIUM else 0),
        label = "loud",
    )
    val size = AvatarSize.Xl
    Row(
        modifier
            .widthIn(max = PairWidth)
            .fillMaxWidth()
            .onVisible { visible = it }
            .drawWithCache {
                val half = size.size.toPx() / 2
                val inset = FaceBox.toPx() / 2 + half
                val line = SoundLine(Offset(inset, half), Offset(this.size.width - inset, half), c, density)
                onDrawBehind {
                    with(line) {
                        if (link == ListenLink.Together || link == ListenLink.Paused || loud > 0f) {
                            waves(phase.floatValue, loud)
                        } else {
                            quiet()
                        }
                        if (link == ListenLink.Coming) dots(phase.floatValue)
                    }
                }
            },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Listener(my, AvatarTone.Me, dim = false)
        Box(Modifier.height(size.size), contentAlignment = Alignment.Center) { Middle(link, animate) }
        Listener(partner, AvatarTone.Partner, dim = link == ListenLink.Apart || link == ListenLink.Coming)
    }
}

@Composable
private fun Listener(
    person: HeroPerson,
    tone: AvatarTone,
    dim: Boolean,
) {
    val c = FloveTheme.colors
    val here by animateFloatAsState(if (dim) 0f else 1f, tween(FloveMotion.MEDIUM), label = "here")
    Column(Modifier.width(FaceBox), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.graphicsLayer {
                alpha = lerp(DIM, 1f, here)
                scaleX = lerp(DIM_SCALE, 1f, here)
                scaleY = scaleX
            },
        ) { Avatar(person.name, size = AvatarSize.Xl, tone = tone, image = person.image) }
        Text(
            person.caption ?: person.name,
            Modifier.padding(top = FloveTheme.spacing.s1),
            style = FloveTheme.type.mood,
            color = if (dim) c.text3 else c.text2,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The round mark between the faces. */
@Composable
private fun Middle(
    link: ListenLink,
    animate: Boolean,
) {
    val c = FloveTheme.colors
    val on = link == ListenLink.Together || link == ListenLink.Paused
    val tint by animateColorAsState(if (on) ActivityType.Music.color else c.roseIcon, label = "middle")
    Crossfade(
        on,
        Modifier
            .size(MiddleSize)
            .background(c.bg, CircleShape)
            .background(tint.copy(alpha = 0.16f), CircleShape)
            .border(1.dp, tint.copy(alpha = 0.55f), CircleShape),
        label = "mark",
    ) { sounding ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (sounding) {
                SoundBars(animate = animate && link == ListenLink.Together)
            } else {
                Icon(FloveIcons.Headphones, null, Modifier.size(FloveTheme.spacing.s6), tint = tint)
            }
        }
    }
}

private val PairWidth = 328.dp
private val FaceBox = 92.dp
private val MiddleSize = 54.dp
