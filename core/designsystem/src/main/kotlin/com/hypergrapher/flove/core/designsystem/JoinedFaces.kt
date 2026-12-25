package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.model.ActivityType

/** One of the two on a hero: the name, the photo and, on Home, whether they are here and how they feel. */
@Immutable
data class HeroPerson(
    val name: String,
    val image: AvatarImage? = null,
    /** They have Flove open right now: a mint ring that sends out waves. */
    val here: Boolean = false,
    /** The feeling they share right now, as a small badge on the avatar. */
    val mood: ImageVector? = null,
    /** They listen to something right now: small moving bars on the avatar (M21F). */
    val listening: Boolean = false,
    /** The line under the avatar ("Deniz", "here now"); null leaves it out. */
    val caption: String? = null,
)

/**
 * Both of us, joined by a line of light with the heart on it (mockup `04-home.html` `.pair`, Home and Us). The light
 * runs along the line from one to the other and back. [onHeart] makes the heart a button (Home: "Thinking of you").
 */
@Composable
fun JoinedFaces(
    my: HeroPerson,
    partner: HeroPerson,
    modifier: Modifier = Modifier,
    heartDescription: String = "",
    onHeart: (() -> Unit)? = null,
    animate: Boolean = true,
) {
    val c = FloveTheme.colors
    val size = if (LocalWindowClass.current.compact) AvatarSize.Lg else AvatarSize.Xl
    var visible by remember { mutableStateOf(false) }
    val run = animate && visible && rememberAnimationsEnabled()
    val travel = rememberLoop(FloveMotion.SCENE, run, rest = 0.25f)
    Row(
        modifier
            .widthIn(max = FacesWidth)
            .fillMaxWidth()
            .onVisible { visible = it }
            .drawWithCache {
                val half = size.size.toPx() / 2
                val top = FaceRing.toPx() + half
                val line = LightLine(Offset(half * 2, top), Offset(this.size.width - half * 2, top), c, density)
                onDrawBehind { with(line) { draw(travel.floatValue) } }
            },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Face(my, AvatarTone.Me, size, run)
        Box(Modifier.size(FloveTheme.sizes.heroHeart, size.size + FaceRing * 2), contentAlignment = Alignment.Center) {
            if (onHeart != null) {
                HeroHeart(heartDescription, onHeart, pulse = animate)
            } else {
                Box(
                    Modifier
                        .size(FloveTheme.spacing.s8)
                        .background(c.bg, CircleShape)
                        .background(FloveBrushes.love, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(FloveIcons.HeartFilled, null, Modifier.size(FloveTheme.spacing.s4), tint = c.onAccent)
                }
            }
        }
        Face(partner, AvatarTone.Partner, size, run)
    }
}

/** An avatar with light around it in the person's colour, the ring of somebody who is here, and their mood. */
@Composable
private fun Face(
    person: HeroPerson,
    tone: AvatarTone,
    size: AvatarSize,
    run: Boolean,
) {
    val c = FloveTheme.colors
    val light = if (tone == AvatarTone.Me) c.violet else c.rose
    val waves = rememberLoop(FloveMotion.PULSE, run && person.here)
    Column(Modifier.widthIn(max = FaceWidth), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .drawWithCache {
                    val radius = this.size.width * 0.85f
                    val center = Offset(this.size.width / 2, this.size.height / 2)
                    val halo =
                        Brush.radialGradient(
                            listOf(light.copy(alpha = 0.45f), Color.Transparent),
                            center,
                            radius,
                        )
                    onDrawBehind {
                        drawCircle(halo, radius, center)
                        if (person.here) hereRing(c.mint, waves.floatValue)
                    }
                }.padding(FaceRing),
        ) {
            Avatar(person.name, size = size, tone = tone, image = person.image)
            if (person.mood != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = MoodOut, y = MoodOut)
                        .size(MoodBadge)
                        .background(c.bg, CircleShape)
                        .padding(2.dp)
                        .background(c.amber.copy(alpha = 0.22f).over(c.card), CircleShape)
                        .border(1.dp, c.amber.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(person.mood, null, Modifier.size(MoodIcon), tint = c.amber) }
            }
            if (person.listening) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = MoodOut, y = -MoodOut)
                        .size(MoodBadge)
                        .background(c.bg, CircleShape)
                        .padding(2.dp)
                        .background(
                            ActivityType.Music.color
                                .copy(alpha = 0.22f)
                                .over(c.card),
                            CircleShape,
                        ).border(1.dp, ActivityType.Music.color.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { SoundBars(Modifier.scale(BARS_SCALE), animate = run) }
            }
        }
        if (person.caption != null) {
            Text(
                person.caption,
                style = FloveTheme.type.mood,
                color = if (person.here) c.mintText else c.text2,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The mint ring of somebody who is here, and one wave going out from it. */
private fun DrawScope.hereRing(
    mint: Color,
    phase: Float,
) {
    val radius = size.minDimension / 2 - 1.5.dp.toPx()
    drawCircle(mint.copy(alpha = 0.6f * (1f - phase)), radius + 12.dp.toPx() * phase, style = Stroke(1.5.dp.toPx()))
    drawCircle(mint, radius, style = Stroke(2.dp.toPx()))
}

/**
 * A soft wide line with a thin bright one in it, and a spot of light that runs there and back. The gradients are made
 * once; a frame only moves the spot (review design polish L1).
 */
private class LightLine(
    private val from: Offset,
    private val to: Offset,
    c: FloveColors,
    density: Float,
) {
    private val colors = listOf(c.violet2, c.roseIcon)
    private val soft = Brush.horizontalGradient(colors.map { it.copy(alpha = 0.22f) }, from.x, to.x)
    private val bright = Brush.horizontalGradient(colors, from.x, to.x)
    private val reach = 14 * density
    private val spot =
        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.8f), Color.Transparent), Offset.Zero, reach)

    fun DrawScope.draw(at: Float) {
        drawLine(soft, from, to, 8.dp.toPx(), StrokeCap.Round)
        drawLine(bright, from, to, 2.dp.toPx(), StrokeCap.Round)
        val there = keyframe(at, FloveMotion.standard, 0f to 0f, 0.5f to 1f, 1f to 0f)
        translate(from.x + (to.x - from.x) * there, from.y) { drawCircle(spot, reach, Offset.Zero) }
    }
}

private val FacesWidth = 288.dp
private val FaceWidth = 92.dp
private val FaceRing = 5.dp
private val MoodBadge = 26.dp
private val MoodOut = 6.dp
private val MoodIcon = 14.dp
private const val BARS_SCALE = 0.62f
