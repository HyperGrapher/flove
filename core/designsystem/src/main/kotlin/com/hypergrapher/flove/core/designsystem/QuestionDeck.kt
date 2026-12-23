package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.model.HandCard
import com.hypergrapher.flove.core.model.QuestionKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

private const val DECK_WIDTH = 200f
private const val DECK_HEIGHT = 124f
private const val CARD_WIDTH = 48f
private const val CARD_HEIGHT = 68f
private const val CARD_CORNER = 8f
private const val SPREAD_X = 66f
private const val SPREAD_Y = 11f
private const val SPREAD_TURN = 15f
private const val NEXT_LIFT = 9f
private const val ICON = 22f
private const val REST = 0.25f

/**
 * Today's questions as a hand of cards. Each card has its kind's colour and symbol; the two dots at its foot light up
 * violet for me and rose for my partner, and a card both answered turns over to its bright side with a heart. The
 * first card I still have to answer stands out of the hand. The hand fans open when it first appears. Decorative: the
 * text next to it says how far we are.
 *
 * Review M19 M1: the still hand is drawn once; only the standing card breathes, in a layer of its own, so a breath
 * redraws nothing.
 */
@Composable
fun QuestionDeck(
    cards: List<HandCard>,
    modifier: Modifier = Modifier,
    width: Dp = FloveTheme.sizes.deckCard,
) {
    val c = FloveTheme.colors
    val animate = rememberAnimationsEnabled()
    var visible by remember { mutableStateOf(false) }
    val next = cards.indexOfFirst { !it.mine }
    val loop = rememberLoop(FloveMotion.SCENE, running = animate && visible && next >= 0, rest = REST)
    val spread = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { spread.animateTo(1f, tween(FloveMotion.DECK, FloveMotion.MEDIUM, FloveMotion.spring)) }
    val icons = QuestionKind.entries.associateWith { rememberVectorPainter(it.icon) }
    val heart = rememberVectorPainter(FloveIcons.HeartFilled)
    val ink = remember(c, cards.size) { DeckInk(c, cards.size) }
    val turns =
        cards.mapIndexed { i, card ->
            animateFloatAsState(
                if (card.open) 1f else 0f,
                tween(if (animate) FloveMotion.DECK else 0, i * FloveMotion.CARD_STAGGER, FloveMotion.standard),
                label = "deckTurn",
            )
        }

    fun DrawScope.handCard(i: Int) {
        val unit = size.width / DECK_WIDTH
        scale(unit, unit, Offset.Zero) {
            val middle = (cards.size - 1) / 2f
            val t = if (middle == 0f) 0f else (i - middle) / middle * spread.value
            val up = if (i == next) STANDING_LIFT else 0f
            val place = Offset(DECK_WIDTH / 2 + t * SPREAD_X, DECK_HEIGHT / 2 + 4f + t * t * SPREAD_Y - up)
            rotate(t * SPREAD_TURN, place) {
                val turn = turns[i].value
                scale(abs(cos(PI * turn)).toFloat().coerceAtLeast(MIN_TURN), 1f, place) {
                    val face = turn > HALF
                    card(
                        card = cards[i],
                        face = face,
                        place = place,
                        look = ink.look(i, cards[i].kind, face, i == next, place),
                        ink = ink,
                        icon = icons.getValue(cards[i].kind),
                        heart = heart,
                    )
                }
            }
        }
    }
    Box(modifier.width(width).aspectRatio(DECK_WIDTH / DECK_HEIGHT).onVisible { visible = it }) {
        Canvas(Modifier.matchParentSize()) { cards.indices.forEach { if (it != next) handCard(it) } }
        // the standing card lies on top, so nothing covers it
        if (next >= 0) {
            Canvas(
                Modifier.matchParentSize().graphicsLayer {
                    val breathed = breath(loop.floatValue) - breath(REST)
                    translationY = -BREATH_LIFT * breathed * size.width / DECK_WIDTH
                },
            ) { handCard(next) }
        }
    }
}

private const val HALF = 0.5f
private const val MIN_TURN = 0.02f
private const val BREATH_LIFT = 2f

/** How far the standing card is out of the hand in the middle of its breath. */
private const val STANDING_LIFT = NEXT_LIFT + 1f

/**
 * The gradients and filters of the cards, kept per card (review M19 M1). They are made again only when a card moves or
 * turns, which is while the hand fans open and when a card is turned over; a still hand allocates nothing.
 */
@Suppress("MagicNumber") // a drawing: places on the card
private class DeckInk(
    val colors: FloveColors,
    count: Int,
) {
    /** What a look was made for. */
    class Key(
        val place: Offset,
        val face: Boolean,
        val standing: Boolean,
        val kind: QuestionKind,
    ) {
        fun isFor(
            place: Offset,
            face: Boolean,
            standing: Boolean,
            kind: QuestionKind,
        ): Boolean {
            val side = this.face == face && this.standing == standing
            return side && this.place == place && this.kind == kind
        }
    }

    class Look(
        val key: Key,
        val glow: Brush?,
        val fill: Brush,
        val line: Color,
        val symbol: ColorFilter,
    )

    private val looks = arrayOfNulls<Look>(count)
    val white = ColorFilter.tint(Color.White)
    val outline = Stroke(1.4f)

    fun look(
        index: Int,
        kind: QuestionKind,
        face: Boolean,
        standing: Boolean,
        place: Offset,
    ): Look {
        val kept = looks[index]
        if (kept != null && kept.key.isFor(place, face, standing, kind)) return kept
        return make(kind, face, standing, place).also { looks[index] = it }
    }

    private fun make(
        kind: QuestionKind,
        face: Boolean,
        standing: Boolean,
        place: Offset,
    ): Look {
        val tone = kind.color
        val glow =
            if (standing || face) {
                val alpha = if (standing) 0.55f else 0.30f
                Brush.radialGradient(listOf(tone.copy(alpha = alpha), Color.Transparent), place, CARD_HEIGHT * 0.8f)
            } else {
                null
            }
        val night = colors.bg
        val fill =
            if (face) {
                listOf(tone.mix(0.75f, Color.White), tone, tone.mix(0.55f, night))
            } else {
                listOf(tone.mix(if (standing) 0.55f else 0.34f, night), tone.mix(0.12f, night))
            }
        val corner = place - Offset(CARD_WIDTH / 2, CARD_HEIGHT / 2)
        return Look(
            key = Key(place, face, standing, kind),
            glow = glow,
            fill = Brush.linearGradient(fill, corner, corner + Offset(CARD_WIDTH, CARD_HEIGHT)),
            line = if (face) Color.White.copy(alpha = 0.55f) else tone.copy(alpha = if (standing) 1f else 0.7f),
            symbol = ColorFilter.tint(if (face) Color.White else tone.mix(0.7f, Color.White)),
        )
    }
}

/** One card, around [place]. */
@Suppress("MagicNumber") // a drawing: places on the card
private fun DrawScope.card(
    card: HandCard,
    face: Boolean,
    place: Offset,
    look: DeckInk.Look,
    ink: DeckInk,
    icon: VectorPainter,
    heart: VectorPainter,
) {
    val topLeft = place - Offset(CARD_WIDTH / 2, CARD_HEIGHT / 2)
    val size = Size(CARD_WIDTH, CARD_HEIGHT)
    val corner = CornerRadius(CARD_CORNER)
    if (look.glow != null) drawCircle(look.glow, CARD_HEIGHT * 0.8f, place)
    drawRoundRect(look.fill, topLeft, size, corner)
    drawRoundRect(look.line, topLeft, size, corner, style = ink.outline)
    at(place + Offset(0f, -9f), ICON, icon, look.symbol)
    if (face) {
        at(place + Offset(0f, 19f), 13f, heart, ink.white)
    } else {
        dot(place + Offset(-6f, 20f), card.mine, ink.colors.violet2)
        dot(place + Offset(6f, 20f), card.theirs, ink.colors.rose)
    }
}

private fun DrawScope.at(
    center: Offset,
    width: Float,
    painter: VectorPainter,
    filter: ColorFilter,
) = translate(center.x - width / 2, center.y - width / 2) {
    with(painter) { draw(Size(width, width), colorFilter = filter) }
}

@Suppress("MagicNumber")
private fun DrawScope.dot(
    center: Offset,
    on: Boolean,
    color: Color,
) {
    if (on) {
        drawCircle(color.copy(alpha = 0.35f), 5.4f, center)
        drawCircle(color, 3.4f, center)
    } else {
        drawCircle(Color.White.copy(alpha = 0.35f), 3f, center, style = Stroke(1.1f))
    }
}

private const val CIRCLE = 360f
private const val TOP = -90f
private const val GAP = 16f
private const val RING_OFF = 0.16f

/**
 * A face with one arc per question around it, lit when that many are done. [label] is what a screen reader says
 * ("Deniz answered 2 of 4").
 */
@Composable
fun StepAvatar(
    initial: String,
    tone: AvatarTone,
    done: Int,
    total: Int,
    label: String,
    modifier: Modifier = Modifier,
    size: AvatarSize = AvatarSize.Sm,
    image: AvatarImage? = null,
) {
    val c = FloveTheme.colors
    val color = if (tone == AvatarTone.Me) c.violet2 else c.rose
    val animate = rememberAnimationsEnabled()
    val lit by animateFloatAsState(done.toFloat(), tween(if (animate) FloveMotion.SLOW else 0), label = "steps")
    Box(
        modifier
            // review M19 L4: only the label is read, not the initial of the avatar as well
            .clearAndSetSemantics { contentDescription = label }
            .drawBehind {
                val stroke = 3.dp.toPx()
                val box = Size(this.size.width - stroke, this.size.height - stroke)
                repeat(total) { i ->
                    val sweep = CIRCLE / total
                    val start = TOP + i * sweep + GAP / 2
                    val style = Stroke(stroke, cap = StrokeCap.Round)
                    val from = Offset(stroke / 2, stroke / 2)
                    drawArc(Color.White.copy(alpha = RING_OFF), start, sweep - GAP, false, from, box, style = style)
                    val part = (lit - i).coerceIn(0f, 1f)
                    if (part > 0f) drawArc(color, start, (sweep - GAP) * part, false, from, box, style = style)
                }
            }.padding(6.dp),
        contentAlignment = Alignment.Center,
    ) { Avatar(initial, size = size, tone = tone, image = image) }
}
