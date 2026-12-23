package com.hypergrapher.flove.core.designsystem.widgets

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.FloveBrushes
import com.hypergrapher.flove.core.designsystem.FloveColors
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTypography
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.HeartFilled
import com.hypergrapher.flove.core.designsystem.SCENE_UNIT
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneInk
import com.hypergrapher.flove.core.designsystem.drawScene
import com.hypergrapher.flove.core.model.widget.WidgetStyle
import kotlin.math.min
import kotlin.math.roundToInt

/** Places and sizes the drawing shares with the layers a launcher lays over it (the heart button, the animations). */
object WidgetSpec {
    /** The touch target of the heart on the feeling widget. */
    val HEART = 52.dp

    /** The heart between the two faces on the days widget. */
    val BADGE = 20.dp

    /** The two sparkles over the cards of the countdown. */
    val SPARKLES = 56.dp
    val CHEVRON = 24.dp
    val HEART_END = 14.dp
    val CHEVRON_END = 10.dp

    /** A style in the picker. */
    val SWATCH = 64.dp

    /** The echo of a heart, drawn around it. */
    val ECHO = 56.dp

    /** Lower than this, a wide widget says it in one line. */
    val LOW = 62.dp

    /** The corner where the system does not name one (Android 8 to 11), as in the mockup. */
    val CORNER = 26.dp
    val FACE_START = 14.dp
    private val WIDE_ENOUGH = 148.dp

    /** A strip of one row rather than a square. */
    fun wide(
        width: Float,
        height: Float,
    ): Boolean = width > height * 1.5f

    /** From the start of the feeling widget to the echo around the face. */
    fun echoStart(height: Dp): Dp = (FACE_START + face(height) / 2 - ECHO / 2).coerceAtLeast(0.dp)

    /** The face on a widget [height] high. */
    fun face(height: Dp): Dp = (height - if (height < LOW) 12.dp else 24.dp).coerceIn(CHEVRON, 54.dp)

    /** Where the sparkles start, from the top: over the cards, which stand higher next to a word than to a number. */
    fun sparkles(
        height: Dp,
        face: WidgetFace.Countdown,
    ): Dp = if (face.isNumber) height * 0.26f else 4.dp

    /** The heart button on a widget [height] high: all of it stays inside. */
    fun heart(height: Dp): Dp = minOf(HEART, height - 8.dp).coerceAtLeast(CHEVRON)

    fun padding(width: Dp): Dp = if (width < WIDE_ENOUGH) 12.dp else 16.dp

    /** The faces on the days widget. */
    fun faces(width: Dp): Dp = if (width < WIDE_ENOUGH) 28.dp else 34.dp

    /** The top right corner of the [BADGE], from the top right corner of the widget. */
    fun badge(width: Dp): Pair<Dp, Dp> {
        val face = faces(width)
        return padding(width) + face * PAIR_WIDTH / 2 - BADGE / 2 to padding(width) + face - BADGE * 0.6f
    }

    /** The two faces overlap by a quarter. */
    internal const val PAIR_WIDTH = 1.75f
}

/** The colours of one style. */
internal class WidgetTone(
    val text: Color,
    val soft: Color,
    val number: Brush,
    val button: Brush,
    val buttonIcon: Brush,
    val ring: Color,
)

/**
 * Draws the faces of the home-screen widgets (M18). A launcher shows only what `RemoteViews` can: no brand font, no
 * gradient, no art. So the whole face is drawn here with the design tokens and handed over as a picture.
 */
@Suppress("MagicNumber", "TooManyFunctions") // a drawing: places and sizes on the face
class WidgetInk(
    private val measurer: TextMeasurer,
    private val c: FloveColors = FloveColors(),
    private val type: FloveTypography = FloveTypography(),
) {
    private val scenes = SceneInk(c)

    private val numbers =
        listOf(type.heroNumber, FloveTypography.compact().heroNumber, type.score, type.number) +
            listOf(type.numberSmall, type.title, type.heading, type.section)
    private val unitStyles = listOf(type.cardName, type.chip, type.pill, type.mood)
    private val titles = listOf(type.cardTitle, type.cardName, type.chip)

    private fun tone(style: WidgetStyle) =
        when (style) {
            WidgetStyle.Glass -> {
                WidgetTone(c.text, c.text2, FloveBrushes.love, FloveBrushes.love, SolidColor(c.onAccent), c.violet2)
            }

            WidgetStyle.Love -> {
                WidgetTone(
                    c.onAccent,
                    c.onAccent.copy(alpha = 0.88f),
                    SolidColor(c.onAccent),
                    SolidColor(c.onAccent),
                    FloveBrushes.love,
                    c.onAccent,
                )
            }

            WidgetStyle.Warm -> {
                WidgetTone(
                    c.onAccent,
                    c.onAccent.copy(alpha = 0.9f),
                    SolidColor(c.onAccent),
                    SolidColor(c.onAccent),
                    FloveBrushes.warm,
                    c.onAccent,
                )
            }
        }

    /** The surface: gradient or glass and its light. [corner] in pixels. */
    fun DrawScope.backdrop(
        style: WidgetStyle,
        face: WidgetFace?,
        corner: Float,
    ) {
        val radius = CornerRadius(corner)
        val shape = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), radius)) }
        clipPath(shape) {
            when (style) {
                WidgetStyle.Love -> {
                    drawRect(FloveBrushes.love)
                    light(c.roseIcon.copy(alpha = 0.20f))
                    shade(c.nightViolet, 0.72f)
                }

                WidgetStyle.Warm -> {
                    drawRect(FloveBrushes.warm)
                    light(c.peach.copy(alpha = 0.24f))
                    shade(c.rosePress, 0.90f)
                    shade(c.bg, 0.42f)
                }

                WidgetStyle.Glass -> {
                    drawRect(c.surface.copy(alpha = 0.60f))
                    drawRect(Glow(c.rose.copy(alpha = 0.18f), 0f, 0f, 0.9f, 1.1f))
                    drawRect(Glow(c.violet.copy(alpha = 0.22f), 1f, 1f, 0.9f, 1.1f))
                }
            }
            if (face is WidgetFace.Days) bigHearts(style)
        }
    }

    /**
     * The hairline border. Apart from [backdrop], so that a launcher's picture of it can be drawn sharp while the soft
     * surface under it has fewer pixels. [corner] in pixels.
     */
    fun DrawScope.edge(corner: Float) {
        val line = 1.dp.toPx()
        val inset = line / 2
        drawRoundRect(
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.08f))),
            Offset(inset, inset),
            Size(size.width - line, size.height - line),
            CornerRadius((corner - inset).coerceAtLeast(0f)),
            style = Stroke(line),
        )
    }

    private fun DrawScope.light(color: Color) = drawRect(Glow(color, 0.12f, -0.05f, 0.95f, 0.9f))

    /** Night behind the text, so small white text reads on the lightest part of the gradient. */
    private fun DrawScope.shade(
        night: Color,
        alpha: Float,
    ) = drawRect(
        Brush.verticalGradient(
            listOf(night.copy(alpha = alpha * 0.55f), night.copy(alpha = alpha * 0.6f), night.copy(alpha = alpha)),
        ),
    )

    /** Two hearts holding on to each other, large and faint, running out of the lower right corner. */
    private fun DrawScope.bigHearts(style: WidgetStyle) {
        val unit = min(size.width, size.height)
        val alpha = if (style == WidgetStyle.Glass) 0.12f else 0.16f
        with(scenes) {
            rotate(-14f, Offset(size.width - unit * 0.10f, size.height - unit * 0.30f)) {
                heart(Offset(size.width - unit * 0.10f, size.height - unit * 0.26f), unit * 0.74f, c.onAccent, alpha)
            }
            rotate(12f, Offset(size.width - unit * 0.40f, size.height - unit * 0.10f)) {
                heart(Offset(size.width - unit * 0.40f, size.height - unit * 0.06f), unit * 0.40f, c.onAccent, alpha)
            }
        }
    }

    /** Everything on the surface except the parts that move or can be tapped on their own. */
    fun DrawScope.content(
        style: WidgetStyle,
        face: WidgetFace,
    ) {
        val tone = tone(style)
        when (face) {
            is WidgetFace.Days -> {
                days(tone, face)
            }

            is WidgetFace.Countdown -> {
                countdown(tone, face)
            }

            is WidgetFace.Feeling -> {
                feeling(tone, face)
            }

            is WidgetFace.Questions -> {
                questions(tone, face)
            }

            is WidgetFace.Invite -> {
                if (WidgetSpec.wide(
                        size.width,
                        size.height,
                    )
                ) {
                    inviteWide(tone, face)
                } else {
                    invite(tone, face)
                }
            }
        }
    }

    private fun DrawScope.days(
        tone: WidgetTone,
        face: WidgetFace.Days,
    ) {
        val pad = WidgetSpec.padding(size.width.toDp()).toPx()
        val d = WidgetSpec.faces(size.width.toDp()).toPx()
        val right = size.width - pad
        person(face.me, Offset(right - d * 1.25f, pad + d / 2), d)
        person(face.partner, Offset(right - d / 2, pad + d / 2), d)
        val cap = line(face.cap, listOf(type.eyebrow), right - pad - d * WidgetSpec.PAIR_WIDTH - 6.dp.toPx())
        draw(cap, tone.soft, Offset(pad, pad + (d - cap.size.height) / 2))
        val width = size.width - 2 * pad
        val room = size.height - 2 * pad - d - 6.dp.toPx()
        val unit = line(face.unit, unitStyles, width)
        val since = line(face.since, listOf(type.caption, type.mood), width).takeIf { room > 84.dp.toPx() }
        val below = unit.size.height + (since?.let { it.size.height + 2.dp.toPx() } ?: 0f)
        val number = line(face.number, numbers, width, room - below)
        var y = size.height - pad - below - number.size.height
        drawText(number, tone.number, Offset(pad - number.size.height * 0.03f, y))
        y += number.size.height
        draw(unit, tone.text, Offset(pad, y))
        y += unit.size.height + 2.dp.toPx()
        since?.let { draw(it, tone.soft, Offset(pad, y)) }
    }

    private fun DrawScope.countdown(
        tone: WidgetTone,
        face: WidgetFace.Countdown,
    ) {
        val pad = WidgetSpec.padding(size.width.toDp()).toPx()
        val width = size.width - 2 * pad
        val number = face.isNumber
        val art = (min(size.width, size.height) * if (number) 0.52f else 0.44f).coerceIn(44.dp.toPx(), 104.dp.toPx())
        // a number leaves room beside it; a word needs the whole width, so the cards move up next to the caption
        val capWidth = if (number) width else width - art + pad
        val cap = block(face.cap, listOf(type.eyebrow, type.tiny), capWidth, lines = 2)
        val room = size.height - 2 * pad - cap.size.height - 6.dp.toPx()
        val detail =
            face.detail
                ?.let {
                    line(
                        it,
                        listOf(type.caption, type.mood),
                        width,
                    )
                }?.takeIf { room > 84.dp.toPx() }
        val title = line(face.line, unitStyles, width)
        val below = title.size.height + (detail?.let { it.size.height + 2.dp.toPx() } ?: 0f)
        val big = line(face.big, numbers, if (number) width - art * 0.62f else width, room - below)
        var y = size.height - pad - below - big.size.height
        val artTop = if (number) size.height - pad - below - art * 0.92f else minOf(pad * 0.5f, y - art * 0.86f)
        art(face.scene, Offset(size.width - art - 2.dp.toPx(), artTop), art)
        draw(cap, tone.soft, Offset(pad, pad))
        drawText(big, tone.number, Offset(pad - big.size.height * 0.03f, y))
        y += big.size.height
        draw(title, tone.text, Offset(pad, y))
        y += title.size.height + 2.dp.toPx()
        detail?.let { draw(it, tone.soft, Offset(pad, y)) }
    }

    private fun DrawScope.art(
        scene: Scene,
        topLeft: Offset,
        width: Float,
    ) = translate(topLeft.x, topLeft.y) {
        scale(width / SCENE_UNIT, width / SCENE_UNIT, Offset.Zero) { drawScene(scenes, scene, REST) }
    }

    private fun DrawScope.feeling(
        tone: WidgetTone,
        face: WidgetFace.Feeling,
    ) {
        val pad = WidgetSpec.FACE_START.toPx()
        val low = size.height < WidgetSpec.LOW.toPx()
        val d = WidgetSpec.face(size.height.toDp()).toPx()
        person(face.partner, Offset(pad + d / 2, size.height / 2), d)
        face.icon?.let { icon ->
            val badge = d * 0.44f
            val center = Offset(pad + d - badge * 0.36f, size.height / 2 + d / 2 - badge * 0.36f)
            drawCircle(tone.ring, badge / 2 + 1.5.dp.toPx(), center)
            drawCircle(c.nightViolet, badge / 2, center)
            icon(icon, center, badge * 0.66f, c.blush)
        }
        val left = pad + d + 14.dp.toPx()
        val right = size.width - WidgetSpec.HEART_END.toPx() - WidgetSpec.HEART.toPx() - 6.dp.toPx()
        lines(tone, left, right, face.cap.takeUnless { low }, if (low) face.short else face.title, face.detail)
    }

    private fun DrawScope.questions(
        tone: WidgetTone,
        face: WidgetFace.Questions,
    ) {
        val pad = 12.dp.toPx()
        val low = size.height < WidgetSpec.LOW.toPx()
        val height = (size.height - (if (low) 10.dp else 18.dp).toPx()).coerceAtMost(62.dp.toPx())
        val hand = height * HAND_WIDTH / HAND_HEIGHT
        translate(pad, (size.height - height) / 2) {
            scale(height / HAND_HEIGHT, height / HAND_HEIGHT, Offset.Zero) { hand(face.cards) }
        }
        val left = pad + hand + 10.dp.toPx()
        val right = size.width - WidgetSpec.CHEVRON_END.toPx() - WidgetSpec.CHEVRON.toPx() - 4.dp.toPx()
        lines(tone, left, right, face.cap.takeUnless { low }, face.title, face.detail)
    }

    /** Eyebrow, title and one more line, centred on the height as a block. */
    private fun DrawScope.lines(
        tone: WidgetTone,
        left: Float,
        right: Float,
        cap: String?,
        title: String,
        detail: String?,
    ) {
        val width = right - left
        val room = size.height - 12.dp.toPx()
        val top = cap?.let { line(it, listOf(type.eyebrow, type.tiny), width) }
        val name = block(title, titles, width, lines = 2, maxHeight = room - (top?.size?.height ?: 0))
        val gap = 2.dp.toPx()
        var height = name.size.height + (top?.let { it.size.height + gap } ?: 0f)
        val foot =
            detail
                ?.let { line(it, listOf(type.caption, type.mood), width) }
                ?.takeIf { height + gap + it.size.height <= room }
        height += foot?.let { it.size.height + gap } ?: 0f
        var y = (size.height - height) / 2
        top?.let {
            draw(it, tone.soft, Offset(left, y))
            y += it.size.height + gap
        }
        draw(name, tone.text, Offset(left, y))
        y += name.size.height + gap
        foot?.let { draw(it, tone.soft, Offset(left, y)) }
    }

    private fun DrawScope.invite(
        tone: WidgetTone,
        face: WidgetFace.Invite,
    ) {
        val pad = WidgetSpec.padding(size.width.toDp()).toPx()
        val width = size.width - 2 * pad
        val title = block(face.title, listOf(type.cardTitle, type.cardName), width, lines = 2)
        val line = block(face.line, listOf(type.small, type.caption, type.mood), width, lines = 3)
        val text = title.size.height + 3.dp.toPx() + line.size.height
        val art = (size.height - 2 * pad - text).coerceIn(0f, 92.dp.toPx())
        if (art > 28.dp.toPx()) art(face.scene, Offset(pad - art * 0.08f, pad - art * 0.08f), art)
        val y = size.height - pad - text
        draw(title, tone.text, Offset(pad, y))
        draw(line, tone.soft, Offset(pad, y + title.size.height + 3.dp.toPx()))
    }

    private fun DrawScope.inviteWide(
        tone: WidgetTone,
        face: WidgetFace.Invite,
    ) {
        val art = (size.height - 10.dp.toPx()).coerceAtMost(72.dp.toPx())
        art(face.scene, Offset(10.dp.toPx(), (size.height - art) / 2), art)
        val left = 10.dp.toPx() + art + 12.dp.toPx()
        val right = size.width - WidgetSpec.CHEVRON_END.toPx() - WidgetSpec.CHEVRON.toPx() - 4.dp.toPx()
        lines(tone, left, right, null, face.title, face.line)
    }

    /** The round heart button, filling the square it is given. */
    fun DrawScope.heartButton(
        style: WidgetStyle,
        state: HeartState,
    ) {
        val tone = tone(style)
        val center = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension / 2 * 0.88f
        val faded = state == HeartState.Sending || state == HeartState.Failed
        if (!faded) {
            val glow = if (style == WidgetStyle.Glass) c.rose else c.onAccent
            drawCircle(
                Brush.radialGradient(
                    0.7f to glow.copy(alpha = 0.45f),
                    1f to Color.Transparent,
                    center = center,
                    radius = size.minDimension / 2,
                ),
                size.minDimension / 2,
                center,
            )
        }
        drawCircle(tone.button, r, center, alpha = if (faded) 0.55f else 1f)
        val heart = if (state == HeartState.Failed) FloveIcons.HeartCrack else FloveIcons.HeartFilled
        icon(heart, center + Offset(0f, r * 0.05f), r * 1.02f, tone.buttonIcon)
    }

    /** The heart between the two faces. */
    fun DrawScope.badge(style: WidgetStyle) {
        val center = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension / 2
        drawCircle(if (style == WidgetStyle.Glass) c.heroBase else c.onAccent, r, center)
        icon(
            FloveIcons.HeartFilled,
            center + Offset(0f, r * 0.06f),
            r * 1.18f,
            if (style == WidgetStyle.Warm) FloveBrushes.warm else FloveBrushes.love,
        )
    }

    fun DrawScope.chevron(style: WidgetStyle) =
        icon(FloveIcons.ChevronRight, Offset(size.width / 2, size.height / 2), size.minDimension, tone(style).soft)

    private fun DrawScope.person(
        person: FacePerson,
        center: Offset,
        d: Float,
    ) {
        val box = Rect(center, d / 2)
        // CSS-style gradients need the size of what they paint, so the fill is drawn in its own square
        translate(box.left, box.top) {
            val circle = Path().apply { addOval(Rect(Offset.Zero, Size(d, d))) }
            clipPath(circle) {
                val fill = if (person.tone == AvatarTone.Me) FloveBrushes.avatarMe else FloveBrushes.avatarPartner
                drawRect(fill, size = Size(d, d))
                val photo = person.photo
                if (photo != null) {
                    val side = min(photo.width, photo.height)
                    drawImage(
                        photo,
                        srcOffset = IntOffset((photo.width - side) / 2, (photo.height - side) / 2),
                        srcSize = IntSize(side, side),
                        dstSize = IntSize(d.roundToInt(), d.roundToInt()),
                    )
                } else {
                    val style = tight(type.label).copy(fontSize = (d * 0.42f).toSp(), fontWeight = type.hero.fontWeight)
                    val text = measurer.measure(person.initial, style.copy(lineHeight = style.fontSize))
                    drawText(text, c.onAccent, Offset((d - text.size.width) / 2, (d - text.size.height) / 2))
                }
            }
        }
        val line = 2.dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.55f), d / 2 - line / 2, center, style = Stroke(line))
    }

    /** Four small cards fanned out, in a box of [HAND_WIDTH] x [HAND_HEIGHT]. */
    private fun DrawScope.hand(cards: List<FaceCard>) {
        val next = cards.indexOfFirst { !it.mine }
        val middle = (cards.size - 1) / 2f
        val order = cards.indices.filter { it != next } + listOfNotNull(next.takeIf { it >= 0 })
        order.forEach { i ->
            val t = if (middle == 0f) 0f else (i - middle) / middle
            val place = Offset(HAND_WIDTH / 2 + t * 23f, HAND_HEIGHT / 2 + 3f + t * t * 5f - if (i == next) 6f else 0f)
            rotate(t * 15f, place) { smallCard(cards[i], place, standing = i == next, rose = i % 2 == 1) }
        }
    }

    private fun DrawScope.smallCard(
        card: FaceCard,
        place: Offset,
        standing: Boolean,
        rose: Boolean,
    ) {
        val size = Size(27f, 38f)
        val topLeft = place - Offset(size.width / 2, size.height / 2)
        val corner = CornerRadius(6f)
        val open = card.mine && card.theirs
        drawRoundRect(c.bg.copy(alpha = 0.28f), topLeft + Offset(0f, 2f), size, corner)
        val fill =
            when {
                open -> listOf(c.onAccent, c.blush)
                rose -> listOf(c.nightRose, c.card)
                else -> listOf(c.nightViolet, c.card)
            }
        drawRoundRect(Brush.verticalGradient(fill, topLeft.y, topLeft.y + size.height), topLeft, size, corner)
        val edge = if (rose) c.roseIcon else c.violet2
        drawRoundRect(
            if (standing) c.onAccent else edge.copy(alpha = 0.8f),
            topLeft,
            size,
            corner,
            style = Stroke(if (standing) 1.6f else 1.1f),
        )
        with(scenes) {
            if (open) {
                heart(place, 14f, c.rose)
            } else {
                heart(place - Offset(0f, 6f), 9f, edge, 0.75f)
                dot(place + Offset(-5f, 10f), card.mine, c.violet2)
                dot(place + Offset(5f, 10f), card.theirs, c.rose)
            }
        }
    }

    private fun DrawScope.dot(
        center: Offset,
        on: Boolean,
        color: Color,
    ) {
        if (on) {
            drawCircle(color.copy(alpha = 0.4f), 4.6f, center)
            drawCircle(color, 3f, center)
        } else {
            drawCircle(Color.White.copy(alpha = 0.45f), 2.5f, center, style = Stroke(1f))
        }
    }

    // --- text -------------------------------------------------------------------------------------------------------

    /** No font padding and no half line above and below: the text sits exactly where it is put. */
    private fun tight(style: TextStyle) =
        style.copy(
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineBreak = LineBreak.Heading,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )

    /** One line in the first of [styles] that fits, or in the last one with an ellipsis. */
    private fun line(
        text: String,
        styles: List<TextStyle>,
        width: Float,
        maxHeight: Float = Float.MAX_VALUE,
    ): TextLayoutResult = block(text, styles, width, lines = 1, maxHeight)

    /** One line in any of [styles] if there is one that fits, otherwise up to [lines] balanced lines. */
    private fun block(
        text: String,
        styles: List<TextStyle>,
        width: Float,
        lines: Int,
        maxHeight: Float = Float.MAX_VALUE,
    ): TextLayoutResult {
        val limit = Constraints(maxWidth = width.coerceAtLeast(1f).toInt())
        var last: TextLayoutResult? = null
        for (count in 1..lines) {
            for (style in styles) {
                val laid = measurer.measure(text, tight(style), TextOverflow.Ellipsis, count > 1, count, limit)
                if (laid.size.height > maxHeight || laid.splitsAWord(text)) continue
                if (!laid.hasVisualOverflow && !laid.isLineEllipsized(laid.lineCount - 1)) return laid
                last = laid
            }
        }
        return last ?: measurer.measure(text, tight(styles.last()), TextOverflow.Ellipsis, false, 1, limit)
    }

    private fun TextLayoutResult.splitsAWord(text: String): Boolean =
        (0 until lineCount - 1).any { line ->
            val end = getLineEnd(line)
            end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()
        }

    private fun DrawScope.draw(
        text: TextLayoutResult,
        color: Color,
        at: Offset,
    ) = drawText(text, color, at)

    // --- icons ------------------------------------------------------------------------------------------------------

    private fun DrawScope.icon(
        icon: ImageVector,
        center: Offset,
        width: Float,
        color: Color,
    ) = icon(icon, center, width, SolidColor(color))

    /** An icon without a composition (a painter needs one): its paths, scaled and in one [brush]. */
    private fun DrawScope.icon(
        icon: ImageVector,
        center: Offset,
        width: Float,
        brush: Brush,
    ) = translate(center.x - width / 2, center.y - width / 2) {
        val unit = width / icon.viewportWidth
        scale(unit, unit, Offset.Zero) {
            // the brush reads the size of what it paints: the icon's own square
            inset(
                0f,
                0f,
                size.width - icon.viewportWidth,
                size.height - icon.viewportHeight,
            ) { nodes(icon.root, brush) }
        }
    }

    private fun DrawScope.nodes(
        node: VectorNode,
        brush: Brush,
    ) {
        when (node) {
            is VectorGroup -> {
                node.forEach { nodes(it, brush) }
            }

            is VectorPath -> {
                val path = node.pathData.toPath()
                if (node.fill != null) drawPath(path, brush)
                if (node.stroke != null) {
                    drawPath(
                        path,
                        brush,
                        style = Stroke(node.strokeLineWidth, cap = node.strokeLineCap, join = node.strokeLineJoin),
                    )
                }
            }
        }
    }

    private companion object {
        /** The middle of a scene's slow breath: how it stands still. */
        const val REST = 0.25f
        const val HAND_WIDTH = 82f
        const val HAND_HEIGHT = 62f
    }
}
