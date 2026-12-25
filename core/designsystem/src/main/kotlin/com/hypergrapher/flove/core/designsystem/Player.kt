package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

private const val MARK_UNIT = 24f

/** Play that turns into pause and back: the two halves of the triangle become the two bars. */
@Suppress("MagicNumber") // a drawing on a 24-unit square
@Composable
fun PlayPauseMark(
    playing: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    color: Color = FloveTheme.colors.text,
) {
    val enabled = rememberAnimationsEnabled()
    val open by animateFloatAsState(
        if (playing) 1f else 0f,
        tween(if (enabled) FloveMotion.MEDIUM else 0, easing = FloveMotion.standard),
        label = "playPause",
    )
    val path = remember { Path() }
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / MARK_UNIT

        fun half(
            triangle: List<Offset>,
            bar: List<Offset>,
        ) {
            path.rewind()
            triangle.indices.forEach { i ->
                val x = lerp(triangle[i].x, bar[i].x, open) * u
                val y = lerp(triangle[i].y, bar[i].y, open) * u
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, color)
            // round corners, like the icons around it
            drawPath(path, color, style = Stroke(2.4f * u, join = StrokeJoin.Round))
        }
        rotate(90f * open) {
            // the bars lie on their side and are turned upright by the same quarter turn
            half(
                listOf(Offset(7.5f, 5f), Offset(19f, 12f), Offset(19f, 12f), Offset(7.5f, 12f)),
                listOf(Offset(5.4f, 6.8f), Offset(18.6f, 6.8f), Offset(18.6f, 8.6f), Offset(5.4f, 8.6f)),
            )
            half(
                listOf(Offset(7.5f, 12f), Offset(19f, 12f), Offset(19f, 12f), Offset(7.5f, 19f)),
                listOf(Offset(5.4f, 15.4f), Offset(18.6f, 15.4f), Offset(18.6f, 17.2f), Offset(5.4f, 17.2f)),
            )
        }
    }
}

private const val RING_LOOP = 2600
private const val RINGS = 2
private const val RING_ALPHA = 0.45f
private const val RING_GROWTH = 0.42f

/**
 * Plays or pauses. On a card it is a round glass button that shows [SoundBars] while its song plays; [big] is the one
 * of a song's page, in the love gradient, with slow rings of sound while it plays.
 */
@Composable
fun PlayButton(
    playing: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    big: Boolean = false,
    loading: Boolean = false,
    animate: Boolean = true,
) {
    val c = FloveTheme.colors
    val interaction = remember { MutableInteractionSource() }
    var visible by remember { mutableStateOf(false) }
    val rings = rememberLoop(RING_LOOP, running = big && playing && animate && visible, rest = RING_REST)
    val size = if (big) FloveTheme.sizes.playButton else 44.dp
    Box(
        modifier
            .size(if (big) size else FloveTheme.sizes.touch)
            .onVisible { visible = it }
            .drawBehind { if (big && playing) soundRings(rings.floatValue, c.rose, c.violet2) }
            .pressScale(interaction)
            .clickable(interaction, indication = null, enabled = !loading, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size)
                .then(
                    if (big) {
                        Modifier.floveGlow(c.rose, CircleShape).clip(CircleShape).background(FloveBrushes.love)
                    } else {
                        Modifier.background(c.fillFaint, CircleShape).border(1.dp, c.line2, CircleShape)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading -> {
                    CircularProgressIndicator(
                        Modifier.size(if (big) 26.dp else 20.dp),
                        color = if (big) Color.White else c.text,
                        strokeWidth = 2.dp,
                    )
                }

                playing && !big -> {
                    SoundBars(animate = animate)
                }

                else -> {
                    PlayPauseMark(playing, size = if (big) 30.dp else 20.dp, color = if (big) Color.White else c.text)
                }
            }
        }
    }
}

private const val RING_REST = 0.35f

private fun DrawScope.soundRings(
    phase: Float,
    from: Color,
    to: Color,
) = repeat(RINGS) { i ->
    val t = (phase + i / RINGS.toFloat()) % 1f
    drawCircle(
        if (i % 2 == 0) from else to,
        radius = size.minDimension / 2 * (1f + RING_GROWTH * t),
        alpha = RING_ALPHA * (1f - t),
        style = Stroke(1.5.dp.toPx()),
    )
}

private const val BAR_REST = 6f
private const val BAR_HELD = 10f

/**
 * Where a song is, from 0 to 1. With [onSeek] a finger can move it: the bar grows, a round grip follows the finger, and
 * the song jumps when it is let go. [spoken] is the place in words, for TalkBack.
 */
@Composable
fun SeekBar(
    fraction: () -> Float,
    spoken: String,
    modifier: Modifier = Modifier,
    onSeek: ((Float) -> Unit)? = null,
    onHold: (Float?) -> Unit = {},
) {
    val c = FloveTheme.colors
    var held by remember { mutableStateOf<Float?>(null) }
    val grown by animateFloatAsState(if (held != null) 1f else 0f, tween(FloveMotion.FAST), label = "seekBar")
    val seek by rememberUpdatedState(onSeek)
    val hold by rememberUpdatedState(onHold)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(if (onSeek != null) FloveTheme.sizes.touch else BAR_REST.dp)
            .semantics {
                stateDescription = spoken
                progressBarRangeInfo = ProgressBarRangeInfo(fraction().coerceIn(0f, 1f), 0f..1f)
                if (onSeek != null) {
                    setProgress { target ->
                        onSeek(target.coerceIn(0f, 1f))
                        true
                    }
                }
            }.then(
                if (onSeek == null) {
                    Modifier
                } else {
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            var at = (down.position.x / size.width).coerceIn(0f, 1f)

                            fun show(value: Float?) {
                                held = value
                                hold(value)
                            }
                            show(at)
                            val finished =
                                horizontalDrag(down.id) { change ->
                                    at = (change.position.x / size.width).coerceIn(0f, 1f)
                                    show(at)
                                    change.consume()
                                }
                            if (finished) seek?.invoke(at)
                            show(null)
                        }
                    }
                },
            ),
    ) {
        val at = (held ?: fraction()).coerceIn(0f, 1f)
        val thick = lerp(BAR_REST, BAR_HELD, grown).dp.toPx()
        val top = (size.height - thick) / 2
        val round = CornerRadius(thick / 2)
        drawRoundRect(c.line2, Offset(0f, top), Size(size.width, thick), round)
        // the gradient belongs to the whole bar, so it doesn't slide while the song plays
        clipRect(right = size.width * at) {
            drawRoundRect(
                Brush.horizontalGradient(listOf(c.rose, c.violet), endX = size.width),
                Offset(0f, top),
                Size(size.width, thick),
                round,
            )
        }
        if (onSeek != null) {
            val middle = Offset((size.width * at).coerceIn(thick / 2, size.width - thick / 2), size.height / 2)
            drawCircle(c.rose.copy(alpha = GRIP_LIGHT * grown), 18.dp.toPx() * grown, middle)
            drawCircle(Color.White, lerp(thick * 0.9f, 9.dp.toPx(), grown), middle)
        }
    }
}

private const val GRIP_LIGHT = 0.3f

private const val VINYL_TURN = 5200
private const val VINYL_PEEK = 0.2f
private const val VINYL_SIZE = 0.93f
private const val COVER_SHIFT = 0.08f
private const val BREATH = 3600
private const val HALO_LOW = 0.28f
private const val HALO_HIGH = 0.5f
private const val HALO_REACH = 0.62f
private const val HALO_MIDDLE = 0.6f
private const val HALO_WIDTH = 1.35f

/**
 * The cover on a song's page. While the song plays its record comes out from behind it and turns, and the light around
 * it in [tone] breathes; paused, the record goes back in. Still with animations off.
 */
@Composable
fun PlayingCover(
    art: SongArt,
    playing: Boolean,
    tone: Color,
    modifier: Modifier = Modifier,
    size: Dp = FloveTheme.sizes.songCover,
    animate: Boolean = true,
) {
    var visible by remember { mutableStateOf(false) }
    val enabled = animate && rememberAnimationsEnabled()
    val out = remember { Animatable(if (playing) 1f else 0f) }
    LaunchedEffect(playing, enabled) {
        val target = if (playing) 1f else 0f
        if (enabled) out.animateTo(target, tween(SLIDE_MS, easing = FloveMotion.standard)) else out.snapTo(target)
    }
    val turn = rememberLoop(VINYL_TURN, running = enabled && visible && playing, rest = 0.1f)
    val breathing = rememberLoop(BREATH, running = enabled && visible && playing)
    val c = FloveTheme.colors
    val vinyl = remember(tone, c) { VinylInk(tone, c) }
    Box(
        modifier.size(size).onVisible { visible = it }.drawBehind {
            val light = lerp(HALO_LOW, HALO_HIGH, breath(breathing.floatValue, 0f)) * out.value
            if (light > 0f) {
                // wider than high: it ends at the cover's upper edge, where a scrolling page would cut it off
                val reach = this.size.minDimension * HALO_REACH
                val middle = center.copy(y = this.size.height * HALO_MIDDLE)
                scale(HALO_WIDTH, 1f, middle) {
                    drawCircle(
                        Brush.radialGradient(
                            listOf(tone.copy(alpha = light), tone.copy(alpha = light), Color.Transparent),
                            middle,
                            reach,
                        ),
                        reach,
                        middle,
                    )
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier.size(size * VINYL_SIZE).graphicsLayer {
                translationX = out.value * VINYL_PEEK * size.toPx()
                rotationZ = turn.floatValue * WHOLE_TURN
                alpha = if (out.value > 0f) 1f else 0f
            },
        ) { with(vinyl) { draw() } }
        SongCover(
            art,
            Modifier.graphicsLayer { translationX = -out.value * COVER_SHIFT * size.toPx() },
            size = size,
        )
    }
}

private const val SLIDE_MS = 700
private const val WHOLE_TURN = 360f
private const val BEAMS = 6

@Suppress("MagicNumber") // a drawing in shares of its radius
private class VinylInk(
    private val tone: Color,
    c: FloveColors,
) {
    private val label = listOf(c.rose, c.violet)
    private val grooves = listOf(0.93f, 0.86f, 0.79f, 0.72f, 0.65f, 0.58f, 0.51f, 0.44f)

    fun DrawScope.draw() {
        val r = size.minDimension / 2
        drawCircle(Color(0xFF0F0D16), r)
        drawCircle(tone.copy(alpha = 0.4f), r - 1.dp.toPx(), style = Stroke(1.dp.toPx()))
        grooves.forEach { drawCircle(Color.White.copy(alpha = 0.07f), r * it, style = Stroke(1.dp.toPx())) }
        // two beams of light on the grooves; they turn with the record, so one sees it move
        listOf(-60f, 120f).forEach { start ->
            repeat(BEAMS) { i ->
                drawArc(
                    Color.White.copy(alpha = 0.022f),
                    start + i * 3f,
                    40f - i * 6f,
                    useCenter = false,
                    topLeft = center - Offset(r * 0.68f, r * 0.68f),
                    size = Size(r * 1.36f, r * 1.36f),
                    style = Stroke(r * 0.5f),
                )
            }
        }
        drawCircle(
            Brush.linearGradient(label, center - Offset(r * 0.3f, r * 0.3f), center + Offset(r * 0.3f, r * 0.3f)),
            r * 0.32f,
        )
        drawCircle(Color(0xFF0F0D16), r * 0.05f)
    }
}

/**
 * How much room the [MiniPlayer] takes above the tab bar; 0 while it is away. The tabs' bottom paddings contain it, so
 * nothing on a tab stays hidden behind it.
 */
val LocalMiniPlayerSpace = compositionLocalOf { 0.dp }

object MiniPlayerDefaults {
    val Height: Dp = 58.dp
    val Gap: Dp = 8.dp
}

/** What Spotify plays, above the tab bar: a tap opens the song, the buttons pause it or put the bar away. */
@Composable
fun MiniPlayer(
    art: SongArt,
    title: String,
    line: String?,
    playing: Boolean,
    fraction: () -> Float,
    labels: MiniPlayerLabels,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    /** Null for a bar that can't be put away. */
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** The line in the colour of music, with the bars of something that plays: "Listening with Deniz". */
    live: Boolean = false,
    animate: Boolean = true,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    val interaction = remember { MutableInteractionSource() }
    GlassSurface(modifier.fillMaxWidth().pressScale(interaction, MINI_PRESSED), shape = shape) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(MiniPlayerDefaults.Height)
                // not glass like the tab bar: it is full of text itself
                .background(c.surface)
                .drawBehind {
                    val line2 = 2.dp.toPx()
                    drawRect(c.line2, Offset(0f, size.height - line2), Size(size.width, line2))
                    drawRect(
                        Brush.horizontalGradient(listOf(c.rose, c.violet), endX = size.width),
                        Offset(0f, size.height - line2),
                        Size(size.width * fraction().coerceIn(0f, 1f), line2),
                    )
                }.clickable(
                    interaction,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = labels.open,
                    onClick = onOpen,
                ).padding(start = FloveTheme.spacing.s2, end = FloveTheme.spacing.s1),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            SongCover(art, size = MINI_COVER)
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = FloveTheme.type.small.copy(fontWeight = FontWeight.Bold),
                    color = c.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (line != null) {
                    Text(
                        line,
                        style = FloveTheme.type.caption,
                        color = if (live) c.mintText else c.text2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (live) SoundBars(animate = animate && playing)
            Row {
                Box(
                    Modifier
                        .size(FloveTheme.sizes.touch)
                        .clickable(role = Role.Button, onClick = onToggle)
                        .semantics { contentDescription = labels.toggle },
                    contentAlignment = Alignment.Center,
                ) { PlayPauseMark(playing) }
                if (onClose != null) FloveIconButton(FloveIcons.X, labels.close, onClose, tint = c.text2)
            }
        }
    }
}

/** What TalkBack says about the bar and its two buttons. */
data class MiniPlayerLabels(
    val open: String,
    val toggle: String,
    val close: String,
)

private const val MINI_PRESSED = 0.985f
private val MINI_COVER = 42.dp
