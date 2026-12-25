package com.hypergrapher.flove.core.designsystem

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.hypergrapher.flove.core.model.ActivityType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The picture of a song: the service's cover at [url], and under it the drawn one that [seed] picks. */
@Immutable
data class SongArt(
    val seed: Int,
    val url: String? = null,
    /** A 4:3 picture that holds a wider one between black bars (YouTube): the middle is enlarged past them. */
    val barred: Boolean = false,
    /** A hum has no cover: its own recording is the picture (M21D). */
    val sound: List<Int>? = null,
)

private const val PAST_THE_BARS = 4f / 3f
private const val COVER_RADIUS = 0.21f
private val BigCoverRadius = 24.dp
private val BigCover = 120.dp

/**
 * A square song cover (docs/design/14-music.md 5.3). The drawn one shows while the real one loads, offline, and for a
 * song without one, so there is never a gap. Decorative: the title stands beside it.
 */
@Composable
fun SongCover(
    art: SongArt,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
) = SongCoverBox(
    art,
    modifier.size(size),
    if (size > BigCover) BigCoverRadius else size * COVER_RADIUS,
)

/** A cover as large as [modifier] makes it, with corners of [radius]. */
@Composable
fun SongCoverBox(
    art: SongArt,
    modifier: Modifier,
    radius: Dp,
) {
    val drawing = drawingOf(art.seed)
    val bars = remember(art.sound) { art.sound?.let { barsOf(it, HUM_BARS) } }
    Box(modifier.clip(RoundedCornerShape(radius)), propagateMinConstraints = true) {
        Canvas(Modifier.fillMaxSize()) { if (bars == null) with(drawing) { draw() } else hum(bars) }
        if (art.url != null) {
            val context = LocalContext.current
            val request =
                remember(art.url) {
                    ImageRequest
                        .Builder(context)
                        .data(art.url)
                        .memoryCacheKey(art.url)
                        .crossfade(true)
                        .build()
                }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier.fillMaxSize().graphicsLayer {
                        val zoom = if (art.barred) PAST_THE_BARS else 1f
                        scaleX = zoom
                        scaleY = zoom
                    },
            )
        }
    }
}

/**
 * The colour a song's page glows in: the strongest one of its cover, worked out off the main thread and remembered, or
 * the drawn cover's own.
 */
@Composable
fun rememberSongTone(art: SongArt): Color {
    val drawn = if (art.sound == null) drawingOf(art.seed).tone else HumTop
    val context = LocalContext.current
    var tone by remember(art) { mutableStateOf(tones[art.url] ?: drawn) }
    LaunchedEffect(art) { art.url?.let { url -> loadSongTone(context, url)?.let { tone = it } } }
    return tone
}

/**
 * Up to five covers in a fan (M21E). [turned]: they are still a question, so the front one lies crooked and a green
 * line runs around it.
 */
@Composable
fun CoverStack(
    covers: List<SongArt>,
    modifier: Modifier = Modifier,
    turned: Boolean = false,
    size: Dp = FloveTheme.sizes.songCoverRow,
) {
    val shown = covers.take(STACK)
    val shift = size * STACK_SHIFT
    val shape = RoundedCornerShape(size * COVER_RADIUS)
    Box(modifier.size(size + shift * (shown.size - 1).coerceAtLeast(0), size)) {
        shown.asReversed().forEachIndexed { i, art ->
            val at = shown.lastIndex - i
            val asks = turned && at == 0
            SongCover(
                art,
                Modifier
                    .offset(x = shift * at)
                    .graphicsLayer {
                        val scale = 1f - STACK_SHRINK * at
                        scaleX = scale
                        scaleY = scale
                        rotationZ = if (asks) -5f else 0f
                    }.then(if (asks) Modifier.border(1.5.dp, ActivityType.Music.color, shape) else Modifier),
                size,
            )
        }
    }
}

private const val STACK = 5
private const val STACK_SHIFT = 0.2f
private const val STACK_SHRINK = 0.09f

/** The strongest colour of the cover at [url]; null when it can't be loaded. A screenshot loads it before it starts. */
suspend fun loadSongTone(
    context: Context,
    url: String,
): Color? {
    tones[url]?.let { return it }
    val request =
        ImageRequest
            .Builder(context)
            .data(url)
            .size(TONE_SAMPLE)
            .allowHardware(false)
            .build()
    val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: return null
    val found =
        withContext(Dispatchers.Default) {
            val palette = Palette.from(image.toBitmap()).generate()
            (palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.dominantSwatch)?.rgb
        }
    return found?.let { Color(it) }?.also { tones[url] = it }
}

private const val TONE_SAMPLE = 112
private const val TONES_KEPT = 100

/** The colours found so far, for the last covers looked at. Only touched from the main thread. */
private val tones =
    object : LinkedHashMap<String?, Color>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String?, Color>): Boolean = size > TONES_KEPT
    }

private const val HUM_BARS = 7
private val HumTop = Color(0xFFF472B6)
private val HumDeep = Color(0xFF4C1D95)

/** The cover of a hum: seven bars of its own sound on the night of the mockups. */
private fun DrawScope.hum(bars: List<Int>) {
    drawRect(Brush.linearGradient(listOf(HumTop, HumDeep), Offset.Zero, Offset(size.width / 2, size.height)))
    val step = size.width * HUM_WIDE / bars.size
    val left = size.width * (1 - HUM_WIDE) / 2
    bars.forEachIndexed { i, level ->
        val half = size.height * (HUM_LOW + HUM_HIGH * level / 100f) / 2
        val x = left + step * (i + 0.5f)
        val middle = size.height / 2
        drawLine(
            Color.White,
            Offset(x, middle - half),
            Offset(x, middle + half),
            strokeWidth = step * 0.46f,
            cap = StrokeCap.Round,
        )
    }
}

private const val HUM_WIDE = 0.72f
private const val HUM_LOW = 0.08f
private const val HUM_HIGH = 0.5f

/** How many drawn covers there are; every seed picks one of them. */
val SongCoverDrawings: Int get() = drawings.size

private fun drawingOf(seed: Int): CoverDrawing = drawings[Math.floorMod(seed, drawings.size)]

private const val UNIT = 100f

/** One shape on the 100-unit square, filled or as a line of [line] units. */
private class Mark(
    shape: String,
    private val color: Color,
    private val line: Float? = null,
) {
    private val path: Path by lazy { PathParser().parsePathString(shape).toPath() }

    fun DrawScope.draw() =
        if (line == null) {
            drawPath(path, color)
        } else {
            drawPath(path, color, style = Stroke(line, cap = StrokeCap.Round))
        }
}

/** A drawn cover: a gradient from [tone] to [deep] and a few [marks]. */
private class CoverDrawing(
    val tone: Color,
    private val deep: Color,
    private vararg val marks: Mark,
) {
    private val sky by lazy { Brush.linearGradient(listOf(tone, deep), Offset.Zero, Offset(UNIT / 2, UNIT)) }

    fun DrawScope.draw() {
        val side = size.minDimension / UNIT
        clipRect {
            scale(side, side, pivot = Offset.Zero) {
                drawRect(sky, size = Size(UNIT, UNIT))
                marks.forEach { with(it) { draw() } }
            }
        }
    }
}

private fun disc(
    x: Int,
    y: Int,
    r: Int,
) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0Z"

private fun box(
    x: Int,
    y: Int,
    w: Int,
    h: Int,
    r: Int = 0,
) = "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${2 * r - w}" +
    "a$r $r 0 0 1 ${-r} ${-r}v${2 * r - h}a$r $r 0 0 1 $r ${-r}Z"

/** The eight covers of the mockups (docs/mockups/music). Their order is what a seed means, so it never changes. */
@Suppress("MagicNumber") // a drawing: places and colours on a 100-unit square
private val drawings: List<CoverDrawing> by lazy {
    listOf(
        // waves
        CoverDrawing(
            Color(0xFF22D3EE),
            Color(0xFF6D28D9),
            Mark(
                "M-5 30C25 10 45 60 105 26M-5 50C25 30 45 80 105 46M-5 70C25 50 45 100 105 66",
                Color.White.copy(alpha = 0.6f),
                5f,
            ),
        ),
        // a ferry
        CoverDrawing(
            Color(0xFF7DD3FC),
            Color(0xFF1E3A8A),
            Mark(disc(70, 30, 13), Color(0xFFFFF7D6)),
            Mark("M0 62q12 -7 25 0t25 0 25 0 25 0v38H0z", Color(0xFF1D4ED8).copy(alpha = 0.65f)),
            Mark("M24 60h44l-7 11H31zM36 60V49h18v11", Color(0xFF0B1537)),
            Mark("M0 76q12 -7 25 0t25 0 25 0 25 0v24H0z", Color(0xFF0B1F55).copy(alpha = 0.85f)),
        ),
        // paper lanterns
        CoverDrawing(
            Color(0xFF4C1D95),
            Color(0xFF160B2E),
            Mark("M26 0v22M54 0v42M77 0v16", Color.White.copy(alpha = 0.35f), 1f),
            Mark(box(18, 22, 16, 21, 5) + box(74, 60, 11, 15, 4), Color(0xFFFDBA74)),
            Mark(box(45, 42, 19, 25, 6), Color(0xFFFB7185)),
            Mark(box(70, 16, 14, 18, 5), Color(0xFFFDE68A)),
            Mark(box(24, 66, 12, 16, 4), Color(0xFFF0ABFC)),
        ),
        // a low sun
        CoverDrawing(
            Color(0xFFFDBA9B),
            Color(0xFFBE3455),
            Mark(disc(50, 52, 27), Color(0xFFFFF1E6)),
            Mark(disc(59, 46, 25), Color(0xFFE8506B)),
            Mark("M12 88h76", Color(0xFFFFF1E6), 3f),
        ),
        // a kitchen window
        CoverDrawing(
            Color(0xFF0F766E),
            Color(0xFF042F2E),
            Mark(box(20, 18, 60, 42), Color(0xFF5EEAD4)),
            Mark("M50 18v42M20 39h60", Color(0xFF042F2E), 3f),
            Mark(box(0, 74, 100, 26), Color(0xFF134E4A)),
            Mark("M58 60h18v9q0 5 -9 5t-9 -5z", Color(0xFFFBBF24)),
        ),
        // the night bus
        CoverDrawing(
            Color(0xFF3B0764),
            Color(0xFF0B0A10),
            Mark(box(12, 52, 13, 12) + box(30, 52, 13, 12) + box(48, 52, 13, 12), Color(0xFFFDE68A)),
            Mark(box(66, 52, 13, 12), Color(0xFFF472B6)),
            Mark("M6 44h82v32H6z", Color(0xFFA78BFA), 3f),
            Mark(disc(24, 78, 6) + disc(70, 78, 6), Color(0xFFA78BFA)),
            Mark(disc(80, 18, 6), Color.White),
        ),
        // three tides
        CoverDrawing(
            Color(0xFFA5F3FC),
            Color(0xFF0E7490),
            Mark("M-5 32q14 -15 28 0t28 0 28 0 28 0M-5 76q14 -15 28 0t28 0 28 0 28 0", Color(0xFF083344), 7f),
            Mark("M-5 54q14 -15 28 0t28 0 28 0 28 0", Color.White, 7f),
        ),
        // half an orange
        CoverDrawing(
            Color(0xFFFCD34D),
            Color(0xFFC2410C),
            Mark(disc(50, 50, 30), Color(0xFFFB923C)),
            Mark("M50 22v56M22 50h56M30 30l40 40M70 30L30 70", Color(0xFFFFF7ED), 3f),
            Mark(disc(50, 50, 30), Color(0xFFFFF7ED), 4f),
        ),
    )
}
