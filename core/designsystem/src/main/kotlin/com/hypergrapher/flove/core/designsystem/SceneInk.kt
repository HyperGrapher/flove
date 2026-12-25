package com.hypergrapher.flove.core.designsystem

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import com.hypergrapher.flove.core.model.ActivityType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val OUTLINE = 1.7f

/** 0 to 1 and back over one loop, without a jump at the ends. [shift] starts it later. */
internal fun breath(
    p: Float,
    shift: Float = 0f,
): Float = (0.5 - 0.5 * cos(2 * PI * (p + shift))).toFloat()

/** The colours and shapes of [SceneArt], made once and kept, so a frame allocates next to nothing. */
@Suppress("MagicNumber", "TooManyFunctions") // a drawing: places on a 100-unit square, one function per scene
internal class SceneInk(
    val c: FloveColors,
) {
    /** The halos of the scenes, each gradient made once (review design polish L1). */
    private val halos = HashMap<HaloKey, Brush>()

    private data class HaloKey(
        val color: Color,
        val center: Offset,
        val radius: Float,
        val alpha: Float,
    )

    val questionInk by lazy { QuestionSceneInk(this) }
    val pinInk by lazy { PinSceneInk(this) }
    val humInk by lazy { HumSceneInk(this) }
    val record by lazy { TurntableInk(c) }
    val whoInk by lazy { WhoInk(this) }

    /** 16 x 14 heart. */
    private val heart: Path =
        PathParser()
            .parsePathString("M8 14C2 9 0 6 0 4C0 1 2 0 4 0C6 0 7 1 8 2.5C9 1 10 0 12 0C14 0 16 1 16 4C16 6 14 9 8 14Z")
            .toPath()

    /** 10 x 10 four-point sparkle. */
    private val sparkle: Path =
        PathParser()
            .parsePathString(
                "M5 0C5.6 3.2 6.8 4.4 10 5C6.8 5.6 5.600 6.800 5 10C4.400 6.800 3.200 5.600 0 5C3.200 " +
                    "4.400 4.400 3.200 5 0Z",
            ).toPath()

    private val crescent: Path =
        Path().apply {
            val whole = Path().apply { addOval(Rect(Offset(48f, 50f), 31f)) }
            val bite = Path().apply { addOval(Rect(Offset(62f, 41f), 26f)) }
            op(whole, bite, PathOperation.Difference)
        }

    private val glass: Path =
        PathParser()
            .parsePathString(
                "M32 28H68C68 34 78 36 78 46V80C78 87 73 92 66 92H34C27 92 22 87 22 80V46C22 36 32 34 32 28Z",
            ).toPath()

    private val flame: Path =
        PathParser()
            .parsePathString(
                "M52 8C55 24 76 34 76 60C76 78 64 90 50 90C36 90 24 78 24 61C24 48 31 40 36 32C38 40 41 43 " +
                    "45 44C43 30 45 18 52 8Z",
            ).toPath()

    private val flameCore: Path =
        PathParser()
            .parsePathString(
                "M51 46C53 55 63 59 63 70C63 79 57 84 50 84C43 84 37 79 37 71C37 65 40 61 43 57C45 61 47 " +
                    "61 48 61C47 55 48 50 51 46Z",
            ).toPath()

    private val bell: Path =
        PathParser()
            .parsePathString("M50 18C36 18 30 28 30 41C30 58 22 62 22 70H78C78 62 70 58 70 41C70 28 64 18 50 18Z")
            .toPath()

    private val cloud: Path =
        PathParser()
            .parsePathString(
                "M30 72C19 72 12 64 12 55C12 46 19 39 28 39C31 27 41 20 52 20C66 20 76 30 77 43C84 44 89 " +
                    "50 89 57C89 66 82 72 74 72Z",
            ).toPath()

    private val mug: Path =
        PathParser()
            .parsePathString(
                "M22 42H70C71 42 72 43 72 44L68 78C67 84 63 88 57 88H35C29 88 25 84 24 78L20 44C20 43 21 42 22 42Z",
            ).toPath()

    private val blanket: Path = Path().apply { lines(24f to 70f, 76f to 70f, 92f to 90f, 8f to 90f) }

    private val basket: Path = Path().apply { lines(23f to 59f, 77f to 59f, 71f to 82f, 29f to 82f) }

    private val boxFront: Path = Path().apply { lines(12f to 54f, 88f to 54f, 80f to 88f, 20f to 88f) }

    private val string: Path = PathParser().parsePathString("M4 10Q50 42 96 10").toPath()

    private val pocket: Path = Path().apply { lines(14f to 40f, 50f to 66f, 86f to 40f, 86f to 84f, 14f to 84f) }
    private val flapDown: Path = Path().apply { lines(15f to 38f, 85f to 38f, 50f to 65f) }
    private val flapUp: Path = Path().apply { lines(15f to 40f, 85f to 40f, 50f to 14f) }
    private val body: Path =
        Path().apply { addRoundRect(RoundRect(Rect(14f, 36f, 86f, 86f), CornerRadius(8f))) }

    private fun Path.lines(vararg points: Pair<Float, Float>) {
        points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }
        close()
    }

    fun DrawScope.halo(
        color: Color,
        center: Offset,
        radius: Float,
        alpha: Float = 0.34f,
    ) = halo(
        halos.getOrPut(HaloKey(color, center, radius, alpha)) {
            haloBrush(color, center, radius, alpha)
        },
        center,
        radius,
    )

    fun DrawScope.halo(
        brush: Brush,
        center: Offset,
        radius: Float,
    ) = drawCircle(brush, radius, center)

    fun haloBrush(
        color: Color,
        center: Offset,
        radius: Float,
        alpha: Float,
    ): Brush = Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center, radius)

    fun DrawScope.heart(
        center: Offset,
        width: Float,
        color: Color,
        alpha: Float = 1f,
    ) = translate(center.x - width / 2, center.y - width * 0.44f) {
        scale(width / 16f, width / 16f, Offset.Zero) { drawPath(heart, color, alpha = alpha.coerceIn(0f, 1f)) }
    }

    fun DrawScope.sparkle(
        center: Offset,
        width: Float,
        color: Color,
        alpha: Float,
    ) = translate(center.x - width / 2, center.y - width / 2) {
        scale(width / 10f, width / 10f, Offset.Zero) { drawPath(sparkle, color, alpha = alpha.coerceIn(0f, 1f)) }
    }

    /** A sheet of dark glass with a lit outline: [paper] at the top runs into the card colour. */
    fun DrawScope.sheet(
        topLeft: Offset,
        size: Size,
        paper: Color,
        line: Color,
        corner: Float = 9f,
    ) = sheet(topLeft, size, paperBrush(topLeft, size, paper), line, corner)

    fun DrawScope.sheet(
        topLeft: Offset,
        size: Size,
        paper: Brush,
        line: Color,
        corner: Float = 9f,
    ) {
        drawRoundRect(paper, topLeft, size, CornerRadius(corner))
        drawRoundRect(line, topLeft, size, CornerRadius(corner), style = Stroke(OUTLINE))
    }

    fun paperBrush(
        topLeft: Offset,
        size: Size,
        paper: Color,
    ): Brush = Brush.verticalGradient(listOf(paper, c.card), topLeft.y, topLeft.y + size.height)

    fun DrawScope.stroke(
        color: Color,
        from: Offset,
        to: Offset,
        width: Float = 3f,
    ) = drawLine(color, from, to, width, StrokeCap.Round)

    fun DrawScope.questions(p: Float) {
        val lift = breath(p)
        halo(c.violet, Offset(50f, 52f), 50f)
        rotate(-12f - 3f * lift, Offset(38f, 54f)) {
            sheet(Offset(15f, 26f), Size(42f, 56f), c.nightViolet, c.violet2)
            stroke(c.violet2.copy(alpha = 0.6f), Offset(23f, 62f), Offset(45f, 62f))
            stroke(c.violet2.copy(alpha = 0.4f), Offset(23f, 70f), Offset(37f, 70f))
        }
        translate(top = -3f * lift) {
            rotate(9f + 3f * lift, Offset(63f, 48f)) {
                sheet(Offset(43f, 19f), Size(42f, 56f), c.nightRose, c.roseIcon)
                heart(Offset(64f, 38f), 21f, c.rose)
                stroke(c.roseIcon.copy(alpha = 0.6f), Offset(52f, 58f), Offset(75f, 58f))
                stroke(c.roseIcon.copy(alpha = 0.4f), Offset(52f, 66f), Offset(65f, 66f))
            }
        }
        sparkle(Offset(30f, 14f), 9f, c.violet2, 0.4f + 0.6f * lift)
        sparkle(Offset(92f, 82f), 7f, c.roseIcon, 1f - 0.6f * lift)
    }

    fun DrawScope.moon(p: Float) {
        val lift = breath(p)
        halo(c.indigo, Offset(48f, 50f), 50f, 0.42f)
        rotate(-6f + 4f * lift, Offset(48f, 50f)) {
            drawPath(crescent, Brush.linearGradient(listOf(c.indigoText, c.violet), Offset(24f, 20f), Offset(66f, 84f)))
            drawPath(crescent, Color.White.copy(alpha = 0.35f), style = Stroke(1.2f))
        }
        val hang = 40f + 3f * lift
        stroke(c.indigoText.copy(alpha = 0.5f), Offset(66f, 25f), Offset(66f, hang), 1f)
        heart(Offset(66f, hang + 6f), 17f, c.rose)
        sparkle(Offset(88f, 26f), 10f, c.text, 0.35f + 0.65f * lift)
        sparkle(Offset(84f, 66f), 7f, c.indigoText, 1f - 0.65f * lift)
        sparkle(Offset(20f, 14f), 7f, c.indigoText, 0.35f + 0.65f * breath(p, 0.3f))
    }

    fun DrawScope.jar(
        p: Float,
        fill: Float,
    ) {
        val lift = breath(p)
        halo(c.rose, Offset(50f, 62f), 48f)
        drawPath(glass, Brush.verticalGradient(listOf(c.nightRose.copy(alpha = 0.75f), c.card), 28f, 92f))
        clipPath(glass) {
            val shown = (JAR_HEARTS.size * fill.coerceIn(0f, 1f)).let { if (fill > 0f) maxOf(1, it.toInt()) else 0 }
            JAR_HEARTS.take(shown).forEachIndexed { i, (x, y, turn) ->
                val tint =
                    when (i % 3) {
                        0 -> c.rose
                        1 -> c.violet2
                        else -> c.peach
                    }
                rotate(turn, Offset(x, y)) { heart(Offset(x, y), 15f, tint) }
            }
        }
        drawPath(glass, c.roseIcon.copy(alpha = 0.85f), style = Stroke(OUTLINE, join = StrokeJoin.Round))
        stroke(Color.White.copy(alpha = 0.35f), Offset(29f, 50f), Offset(29f, 70f), 2.4f)
        // the lid floats a little and lets one more heart in
        translate(top = -4f * lift) {
            rotate(-5f * lift, Offset(30f, 24f)) {
                sheet(Offset(29f, 17f), Size(42f, 9f), c.peach.over(c.card), c.peachText, 4f)
            }
        }
        heart(Offset(82f, 22f - 6f * lift), 11f, c.pinkText, 0.4f + 0.6f * lift)
    }

    private fun DrawScope.envelopeBack() {
        halo(c.peach, Offset(50f, 60f), 50f)
        drawPath(body, Brush.verticalGradient(listOf(c.nightRose, c.card), 36f, 86f))
    }

    fun DrawScope.envelope(p: Float) {
        val lift = breath(p)
        envelopeBack()
        drawPath(pocket, c.peach.copy(alpha = 0.10f))
        drawPath(
            flapDown,
            Brush.verticalGradient(listOf(c.peach.copy(alpha = 0.55f), c.rose.copy(alpha = 0.5f)), 38f, 65f),
        )
        drawPath(flapDown, c.peachText.copy(alpha = 0.8f), style = Stroke(OUTLINE, join = StrokeJoin.Round))
        drawPath(body, c.peach, style = Stroke(OUTLINE))
        val beat = 1f + 0.06f * lift
        scale(beat, beat, Offset(50f, 60f)) {
            drawCircle(FloveBrushes.warm, 11f, Offset(50f, 60f))
            heart(Offset(50f, 60.5f), 11f, c.onAccent)
        }
    }

    fun DrawScope.envelopeOpen(p: Float) {
        val lift = breath(p)
        envelopeBack()
        drawPath(
            flapUp,
            Brush.verticalGradient(listOf(c.rose.copy(alpha = 0.5f), c.peach.copy(alpha = 0.4f)), 14f, 40f),
        )
        drawPath(flapUp, c.peachText.copy(alpha = 0.7f), style = Stroke(OUTLINE, join = StrokeJoin.Round))
        val top = 24f - 5f * lift
        drawRoundRect(c.text, Offset(24f, top), Size(52f, 54f), CornerRadius(5f))
        heart(Offset(50f, top + 14f), 14f, c.rose)
        stroke(c.violet2.copy(alpha = 0.55f), Offset(33f, top + 26f), Offset(67f, top + 26f), 2.4f)
        clipPath(body) { drawPath(pocket, Brush.verticalGradient(listOf(c.nightRose, c.nightViolet), 40f, 86f)) }
        drawPath(pocket, c.peach, style = Stroke(OUTLINE, join = StrokeJoin.Round))
        sparkle(Offset(88f, 22f), 10f, c.peachText, 0.4f + 0.6f * lift)
        sparkle(Offset(12f, 26f), 7f, c.pinkText, 1f - 0.6f * lift)
    }

    private fun DrawScope.photo(
        topLeft: Offset,
        sky: List<Color>,
        hill: Color,
    ) {
        drawRoundRect(c.text, topLeft, Size(46f, 54f), CornerRadius(5f))
        val frame = Rect(topLeft + Offset(4f, 4f), Size(38f, 37f))
        drawRoundRect(
            Brush.verticalGradient(sky, frame.top, frame.bottom),
            frame.topLeft,
            frame.size,
            CornerRadius(3f),
        )
        drawCircle(c.amberText, 4.5f, frame.topLeft + Offset(27f, 11f))
        clipPath(Path().apply { addRoundRect(RoundRect(frame, CornerRadius(3f))) }) {
            drawCircle(hill, 22f, frame.topLeft + Offset(8f, 46f))
            drawCircle(hill.mix(0.7f, Color.Black), 20f, frame.topLeft + Offset(34f, 48f))
        }
    }

    fun DrawScope.photos(p: Float) {
        val lift = breath(p)
        halo(c.violet, Offset(50f, 54f), 50f)
        rotate(-15f - 3f * lift, Offset(40f, 60f)) {
            photo(Offset(16f, 26f), listOf(c.violet, c.nightViolet), c.indigo)
        }
        translate(top = -3f * lift) {
            rotate(9f + 3f * lift, Offset(60f, 56f)) {
                photo(Offset(40f, 20f), listOf(c.peach, c.rose), c.violet)
                heart(Offset(63f, 67.500f), 8f, c.rose)
            }
        }
        sparkle(Offset(26f, 14f), 9f, c.violet2, 0.4f + 0.6f * lift)
    }

    fun DrawScope.moreScenes(
        scene: Scene,
        p: Float,
    ) {
        when (scene) {
            Scene.Calendar -> calendar(p)
            Scene.Hearts -> hearts(p)
            Scene.Flame -> flame(p)
            Scene.Bell -> bell(p)
            Scene.Bubbles -> bubbles(p)
            Scene.Cup -> cup(p)
            Scene.Picnic -> picnic(p)
            Scene.Checklist -> checklist(p)
            Scene.Lifebuoy -> lifebuoy(p)
            Scene.Chest -> chest(p)
            Scene.Parting -> parting(p)
            Scene.Balloon -> balloon(p)
            Scene.Guess, Scene.PickOne, Scene.YesNo, Scene.Write -> questionScene(this@SceneInk, scene, p)
            Scene.Crown -> crown(this@SceneInk, p)
            Scene.Pins -> pins(this@SceneInk, p)
            Scene.Hum, Scene.Record, Scene.WhoSent -> songGame(scene, p)
            else -> cloud(p)
        }
    }

    private fun DrawScope.songGame(
        scene: Scene,
        p: Float,
    ) = when (scene) {
        Scene.Record -> mysteryRecord(this@SceneInk, p)
        Scene.WhoSent -> whoSent(this@SceneInk, p)
        else -> hum(this@SceneInk, p)
    }

    private fun DrawScope.calendar(p: Float) {
        val lift = breath(p)
        val sky = ActivityType.Calendar.color
        halo(sky, Offset(50f, 54f), 50f, 0.28f)
        rotate(-5f + 3f * lift, Offset(50f, 54f)) {
            sheet(Offset(20f, 24f), Size(60f, 60f), sky.copy(alpha = 0.22f).over(c.card), sky, 11f)
            stroke(sky.copy(alpha = 0.5f), Offset(21f, 40f), Offset(79f, 40f), 1.4f)
            stroke(c.text, Offset(36f, 18f), Offset(36f, 29f), 3.4f)
            stroke(c.text, Offset(64f, 18f), Offset(64f, 29f), 3.4f)
            repeat(6) { i ->
                drawCircle(
                    Color.White.copy(alpha = 0.28f),
                    2.2f,
                    Offset(31f + (i % 2) * 38f, 50f + (i / 2) * 12f),
                )
            }
            val beat = 1f + 0.08f * lift
            scale(beat, beat, Offset(50f, 62f)) { heart(Offset(50f, 62f), 22f, c.rose) }
        }
    }

    private fun DrawScope.hearts(p: Float) {
        val lift = breath(p)
        halo(c.rose, Offset(34f, 54f), 38f)
        halo(c.violet, Offset(66f, 50f), 38f)
        val close = 3f * lift
        rotate(-10f, Offset(36f, 54f)) {
            heart(Offset(36f + close, 54f), 46f, c.rose.copy(alpha = 0.9f))
        }
        rotate(10f, Offset(66f, 48f)) {
            val at = Offset(65f - close, 48f)
            heart(at, 46f, c.violet, 0.82f)
            translate(at.x - 23f, at.y - 20f) {
                scale(46f / 16f, 46f / 16f, Offset.Zero) {
                    drawPath(heart, c.violetText, style = Stroke(0.6f, join = StrokeJoin.Round))
                }
            }
        }
        sparkle(Offset(50f, 16f - 2f * lift), 10f, c.text, 0.3f + 0.7f * lift)
    }

    private fun DrawScope.flame(p: Float) {
        val flicker = breath(p * 3f % 1f)
        halo(c.peach, Offset(50f, 58f), 50f, 0.4f)
        scale(1f - 0.03f * flicker, 1f + 0.05f * flicker, Offset(50f, 90f)) {
            drawPath(flame, Brush.verticalGradient(listOf(c.peach, c.rose, c.violet), 8f, 92f))
        }
        scale(1f + 0.05f * flicker, 1f - 0.06f * flicker, Offset(50f, 84f)) {
            drawPath(flameCore, Brush.verticalGradient(listOf(c.amberText, c.peach), 46f, 84f))
        }
    }

    private fun DrawScope.bell(p: Float) {
        // rings for the first quarter of the loop, then rests
        val swing = if (p < 0.24f) (sin(p / 0.24f * 4 * PI) * (1f - p / 0.24f)).toFloat() else 0f
        halo(c.violet, Offset(50f, 50f), 48f)
        rotate(12f * swing, Offset(50f, 18f)) {
            drawCircle(c.peach, 7f, Offset(50f + 4f * swing, 74f))
            drawPath(
                bell,
                Brush.verticalGradient(listOf(c.nightViolet, c.violet.copy(alpha = 0.6f).over(c.card)), 18f, 70f),
            )
            drawPath(bell, c.violet2, style = Stroke(OUTLINE, join = StrokeJoin.Round))
            stroke(c.violet2, Offset(50f, 12f), Offset(50f, 18f), 4f)
            heart(Offset(50f, 46f), 16f, c.rose)
        }
        drawCircle(c.rose, 8f, Offset(74f, 26f))
        drawCircle(c.bg, 8f, Offset(74f, 26f), style = Stroke(2f))
    }

    private fun DrawScope.bubbles(p: Float) {
        val lift = breath(p)
        halo(c.violet, Offset(50f, 52f), 50f)
        translate(top = 2f * lift) {
            sheet(Offset(12f, 22f), Size(52f, 36f), c.nightViolet, c.violet2, 14f)
            stroke(c.violet2.copy(alpha = 0.6f), Offset(24f, 36f), Offset(50f, 36f))
            stroke(c.violet2.copy(alpha = 0.4f), Offset(24f, 45f), Offset(40f, 45f))
        }
        translate(top = -3f * lift) {
            sheet(Offset(42f, 48f), Size(46f, 34f), c.nightRose, c.roseIcon, 14f)
            heart(Offset(65f, 65f), 18f, c.rose)
        }
        sparkle(Offset(82f, 28f), 9f, c.roseIcon, 0.4f + 0.6f * lift)
    }

    private fun DrawScope.cloud(p: Float) {
        val lift = breath(p)
        halo(c.sky, Offset(50f, 50f), 50f, 0.26f)
        translate(left = 2f * lift - 1f) {
            drawPath(cloud, Brush.verticalGradient(listOf(c.nightViolet, c.card), 20f, 72f))
            drawPath(cloud, c.violet2, style = Stroke(OUTLINE, join = StrokeJoin.Round))
            // two dots of a line with a gap where the heart should be
            repeat(3) { i ->
                val on = breath(p, i * 0.2f)
                drawCircle(c.roseIcon.copy(alpha = 0.3f + 0.7f * on), 3.2f, Offset(38f + i * 12f, 48f))
            }
        }
        stroke(c.violet2.copy(alpha = 0.5f), Offset(50f, 78f), Offset(50f, 82f), 2.4f)
        heart(Offset(50f, 90f), 11f, c.rose, 0.35f + 0.4f * lift)
    }

    private fun DrawScope.cup(p: Float) {
        val lift = breath(p)
        halo(c.rose, Offset(48f, 60f), 50f, 0.36f)
        drawArc(
            c.roseIcon,
            -80f,
            160f,
            false,
            Offset(62f, 48f),
            Size(24f, 24f),
            style = Stroke(3.4f, cap = StrokeCap.Round),
        )
        drawPath(mug, Brush.verticalGradient(listOf(c.nightRose, c.card), 40f, 88f))
        clipPath(mug) {
            val top = 54f - 3f * lift
            val wave =
                Path().apply {
                    moveTo(16f, top)
                    for (x in 16..80 step 4) lineTo(x.toFloat(), top + 1.8f * sin(x / 9f + 2 * PI * p).toFloat())
                    lineTo(80f, 92f)
                    lineTo(16f, 92f)
                    close()
                }
            drawPath(wave, Brush.verticalGradient(listOf(c.roseIcon, c.rose, c.rosePress), top, 88f))
        }
        drawPath(mug, c.roseIcon, style = Stroke(OUTLINE, join = StrokeJoin.Round))
        // two hearts rise where the steam would be, one after the other
        repeat(2) { i ->
            val t = (p + i * 0.5f) % 1f
            heart(
                Offset(38f + 18f * i + 3f * sin(t * 2 * PI).toFloat(), 38f - 28f * t),
                10f + 5f * t,
                if (i == 0) c.roseIcon else c.violet2,
                (sin(t * PI)).toFloat(),
            )
        }
    }

    private fun DrawScope.picnic(p: Float) {
        val lift = breath(p)
        halo(c.amber, Offset(50f, 58f), 50f, 0.28f)
        drawPath(string, c.amberText.copy(alpha = 0.45f), style = Stroke(1.2f))
        LIGHTS.forEachIndexed { i, (x, y) ->
            val on = breath(p, i * 0.19f)
            drawCircle(c.amber.copy(alpha = 0.10f + 0.22f * on), 7f, Offset(x, y + 3f))
            drawCircle(c.amberText.copy(alpha = 0.55f + 0.45f * on), 2.6f, Offset(x, y + 3f))
        }
        drawPath(
            blanket,
            Brush.verticalGradient(listOf(c.rose.copy(alpha = 0.55f).over(c.card), c.nightRose), 68f, 92f),
        )
        clipPath(blanket) {
            repeat(4) { i ->
                stroke(c.roseText.copy(alpha = 0.35f), Offset(26f + i * 16f, 68f), Offset(16f + i * 22f, 92f), 2.4f)
            }
            stroke(c.roseText.copy(alpha = 0.35f), Offset(8f, 80f), Offset(92f, 80f), 2.4f)
        }
        // a woven basket: a wide low handle, an open lid with something warm looking out
        drawArc(c.peachText, 180f, 180f, false, Offset(27f, 40f), Size(46f, 36f), style = Stroke(2.2f))
        heart(Offset(41f, 54f - 2f * lift), 13f, c.rose)
        drawCircle(c.mint, 5f, Offset(57f, 55f - lift))
        drawPath(
            basket,
            Brush.verticalGradient(listOf(c.peach.copy(alpha = 0.75f).over(c.card), c.nightRose), 58f, 82f),
        )
        clipPath(basket) {
            repeat(
                2,
            ) { i ->
                stroke(
                    c.peachText.copy(alpha = 0.4f),
                    Offset(22f, 67f + i * 7f),
                    Offset(78f, 67f + i * 7f),
                    1.3f,
                )
            }
            repeat(
                6,
            ) { i ->
                stroke(
                    c.peachText.copy(alpha = 0.3f),
                    Offset(28f + i * 9f, 60f),
                    Offset(30f + i * 8f, 82f),
                    1.3f,
                )
            }
        }
        drawPath(basket, c.peachText, style = Stroke(OUTLINE, join = StrokeJoin.Round))
        heart(Offset(80f, 44f - 4f * lift), 9f, c.pinkText, 0.3f + 0.6f * lift)
    }

    private fun DrawScope.chest(p: Float) {
        val lift = breath(p)
        halo(c.sky, Offset(50f, 54f), 50f, 0.3f)
        rotate(-9f, Offset(38f, 48f)) {
            sheet(Offset(26f, 20f - 4f * lift), Size(28f, 40f), c.nightViolet, c.violet2, 5f)
            repeat(3) { i ->
                val y = 29f + i * 7f - 4f * lift
                stroke(c.violet2.copy(alpha = 0.5f), Offset(32f, y), Offset(if (i == 2) 41f else 48f, y))
            }
        }
        rotate(8f, Offset(62f, 46f)) {
            sheet(Offset(50f, 16f - 6f * lift), Size(28f, 40f), c.nightRose, c.roseIcon, 5f)
            heart(Offset(64f, 32f - 6f * lift), 13f, c.rose)
        }
        // the open lid behind, then the front of the box
        drawPath(boxFront, Brush.verticalGradient(listOf(c.sky.copy(alpha = 0.34f).over(c.card), c.card), 54f, 88f))
        drawPath(boxFront, c.sky, style = Stroke(OUTLINE, join = StrokeJoin.Round))
        stroke(c.sky.copy(alpha = 0.6f), Offset(42f, 66f), Offset(58f, 66f), 3f)
        sparkle(Offset(86f, 28f), 9f, c.sky, 0.35f + 0.65f * lift)
    }

    private fun DrawScope.parting(p: Float) {
        val lift = breath(p)
        val apart = 4f * lift
        halo(c.rose, Offset(28f, 46f), 34f, 0.26f)
        halo(c.violet, Offset(72f, 46f), 34f, 0.26f)
        val thread =
            Path().apply {
                moveTo(28f - apart, 56f)
                cubicTo(34f, 88f - 8f * lift, 66f, 88f - 8f * lift, 72f + apart, 56f)
            }
        drawPath(thread, c.text.copy(alpha = 0.42f), style = Stroke(1.6f, cap = StrokeCap.Round))
        rotate(-12f - 3f * lift, Offset(28f, 44f)) { heart(Offset(28f - apart, 44f), 34f, c.rose, 0.9f) }
        rotate(12f + 3f * lift, Offset(72f, 44f)) { heart(Offset(72f + apart, 44f), 34f, c.violet, 0.9f) }
    }

    private fun DrawScope.balloon(p: Float) {
        val lift = breath(p)
        halo(c.rose, Offset(50f, 40f), 48f, 0.34f)
        val top = 42f - 5f * lift
        val sway = 3f * sin(p * 2 * PI).toFloat()
        val line =
            Path().apply {
                moveTo(50f + sway, top + 20f)
                cubicTo(44f, top + 32f, 58f, top + 40f, 49f - sway, 94f)
            }
        drawPath(line, c.roseIcon.copy(alpha = 0.7f), style = Stroke(1.5f, cap = StrokeCap.Round))
        rotate(sway, Offset(50f, top + 20f)) {
            heart(Offset(50f + sway, top), 52f, c.rose)
            drawOval(Color.White.copy(alpha = 0.32f), Offset(35f + sway, top - 15f), Size(8f, 12f))
        }
        sparkle(Offset(16f, 30f), 9f, c.violet2, 0.3f + 0.7f * lift)
        sparkle(Offset(84f, 58f), 7f, c.amberText, 1f - 0.7f * lift)
    }

    private fun DrawScope.checklist(p: Float) {
        val lift = breath(p)
        halo(c.mint, Offset(50f, 54f), 50f, 0.28f)
        rotate(-4f + 2f * lift, Offset(50f, 54f)) {
            sheet(Offset(22f, 18f), Size(56f, 70f), c.mint.copy(alpha = 0.2f).over(c.card), c.mint, 10f)
            repeat(3) { i ->
                val y = 36f + i * 18f
                val ticked = i < 2 || lift > 0.5f
                val pop = if (i == 2) ((lift - 0.5f) * 4f).coerceIn(0f, 1f) else 1f
                drawCircle(c.mint.copy(alpha = 0.55f), 5.6f, Offset(34f, y), style = Stroke(1.5f))
                if (ticked) {
                    drawCircle(c.mint, 5.8f * pop, Offset(34f, y))
                    stroke(c.bg, Offset(31.4f, y), Offset(33.4f, y + 2.2f), 1.7f * pop)
                    stroke(c.bg, Offset(33.4f, y + 2.2f), Offset(36.8f, y - 2f), 1.7f * pop)
                }
                stroke(
                    if (ticked) c.mintText.copy(alpha = 0.45f) else c.text.copy(alpha = 0.7f),
                    Offset(46f, y),
                    Offset(if (i == 1) 62f else 69f, y),
                )
            }
        }
        heart(Offset(78f, 20f), 17f + 2f * lift, c.rose)
        sparkle(Offset(16f, 26f), 8f, c.mintText, 0.35f + 0.65f * lift)
    }

    private fun DrawScope.lifebuoy(p: Float) {
        val lift = breath(p)
        halo(c.indigo, Offset(50f, 48f), 50f, 0.42f)
        val at = Offset(50f, 45f - 3f * lift)
        rotate(-7f + 14f * lift, at) {
            drawCircle(c.nightViolet, 22f, at, style = Stroke(15f))
            repeat(4) { i ->
                drawArc(
                    c.indigo,
                    i * 90f + 22f,
                    46f,
                    false,
                    at - Offset(22f, 22f),
                    Size(44f, 44f),
                    style = Stroke(15f),
                )
            }
            drawCircle(c.indigoText, 29.5f, at, style = Stroke(1.4f))
            drawCircle(c.indigoText.copy(alpha = 0.7f), 14.5f, at, style = Stroke(1.4f))
        }
        heart(at + Offset(0f, 0.5f), 16f + 1.500f * lift, c.rose)
        repeat(3) { i ->
            val shift = 3f * sin(2 * PI * (p + i * 0.25)).toFloat()
            val half = 34f - 9f * i
            stroke(
                c.indigoText.copy(alpha = 0.55f - 0.14f * i),
                Offset(50f - half + shift, 80f + i * 6f),
                Offset(50f + half + shift, 80f + i * 6f),
                2.2f,
            )
        }
        sparkle(Offset(88f, 20f), 8f, c.indigoText, 0.35f + 0.65f * lift)
    }

    private companion object {
        /** Where the lamps hang on the string over the picnic. */
        val LIGHTS = listOf(14f to 15f, 32f to 23f, 50f to 26f, 68f to 23f, 86f to 15f)

        /** Where the hearts lie in the jar, bottom first, with their turn. */
        val JAR_HEARTS =
            listOf(
                Triple(34f, 82f, -14f),
                Triple(51f, 84f, 8f),
                Triple(66f, 81f, 20f),
                Triple(42f, 71f, 16f),
                Triple(59f, 70f, -12f),
                Triple(32f, 61f, -20f),
                Triple(49f, 58f, 6f),
                Triple(68f, 59f, 18f),
            )
    }
}
