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
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.model.QuestionKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/** One of today's questions in the [QuestionDeck]: its kind and which of us answered it. */
data class DeckCard(
    val kind: QuestionKind,
    val mine: Boolean = false,
    val theirs: Boolean = false,
) {
    val open: Boolean get() = mine && theirs
}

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
 */
@Composable
fun QuestionDeck(
    cards: List<DeckCard>,
    modifier: Modifier = Modifier,
    width: Dp = FloveTheme.sizes.deckCard,
) {
    val c = FloveTheme.colors
    val animate = rememberAnimationsEnabled()
    var visible by remember { mutableStateOf(false) }
    val loop = rememberLoop(FloveMotion.SCENE, running = animate && visible, rest = REST)
    val spread = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { spread.animateTo(1f, tween(FloveMotion.DECK, FloveMotion.MEDIUM, FloveMotion.spring)) }
    val icons = QuestionKind.entries.associateWith { rememberVectorPainter(it.icon) }
    val heart = rememberVectorPainter(FloveIcons.HeartFilled)
    val turns =
        cards.mapIndexed { i, card ->
            animateFloatAsState(
                if (card.open) 1f else 0f,
                tween(if (animate) FloveMotion.DECK else 0, i * FloveMotion.CARD_STAGGER, FloveMotion.standard),
                label = "deckTurn",
            )
        }
    val next = cards.indexOfFirst { !it.mine }
    // the standing card is drawn last, so nothing covers it
    val order = cards.indices.filter { it != next } + listOfNotNull(next.takeIf { it >= 0 })
    Canvas(modifier.width(width).aspectRatio(DECK_WIDTH / DECK_HEIGHT).onVisible { visible = it }) {
        val unit = size.width / DECK_WIDTH
        val lift = breath(loop.floatValue)
        scale(unit, unit, Offset.Zero) {
            order.forEach { i ->
                val middle = (cards.size - 1) / 2f
                val t = if (middle == 0f) 0f else (i - middle) / middle * spread.value
                val up = if (i == next) NEXT_LIFT + 2f * lift else 0f
                val place = Offset(DECK_WIDTH / 2 + t * SPREAD_X, DECK_HEIGHT / 2 + 4f + t * t * SPREAD_Y - up)
                rotate(t * SPREAD_TURN, place) {
                    val turn = turns[i].value
                    scale(abs(cos(PI * turn)).toFloat().coerceAtLeast(MIN_TURN), 1f, place) {
                        card(
                            card = cards[i],
                            face = turn > HALF,
                            standing = i == next,
                            place = place,
                            colors = c,
                            icon = icons.getValue(cards[i].kind),
                            heart = heart,
                        )
                    }
                }
            }
        }
    }
}

private const val HALF = 0.5f
private const val MIN_TURN = 0.02f

@Suppress("MagicNumber") // a drawing: places on the card
private fun DrawScope.card(
    card: DeckCard,
    face: Boolean,
    standing: Boolean,
    place: Offset,
    colors: FloveColors,
    icon: VectorPainter,
    heart: VectorPainter,
) {
    val tone = card.kind.color
    val topLeft = place - Offset(CARD_WIDTH / 2, CARD_HEIGHT / 2)
    val size = Size(CARD_WIDTH, CARD_HEIGHT)
    val corner = CornerRadius(CARD_CORNER)
    if (standing || face) {
        val glow = if (standing) 0.55f else 0.30f
        drawCircle(
            Brush.radialGradient(listOf(tone.copy(alpha = glow), Color.Transparent), place, CARD_HEIGHT * 0.8f),
            CARD_HEIGHT * 0.8f,
            place,
        )
    }
    val night = colors.bg
    val fill =
        if (face) {
            listOf(tone.mix(0.75f, Color.White), tone, tone.mix(0.55f, night))
        } else {
            listOf(tone.mix(if (standing) 0.55f else 0.34f, night), tone.mix(0.12f, night))
        }
    drawRoundRect(Brush.linearGradient(fill, topLeft, topLeft + Offset(CARD_WIDTH, CARD_HEIGHT)), topLeft, size, corner)
    drawRoundRect(
        if (face) Color.White.copy(alpha = 0.55f) else tone.copy(alpha = if (standing) 1f else 0.7f),
        topLeft,
        size,
        corner,
        style = Stroke(1.4f),
    )
    val symbol = if (face) Color.White else tone.mix(0.7f, Color.White)
    at(place + Offset(0f, -9f), ICON, icon, symbol)
    if (face) {
        at(place + Offset(0f, 19f), 13f, heart, Color.White)
    } else {
        dot(place + Offset(-6f, 20f), card.mine, colors.violet2)
        dot(place + Offset(6f, 20f), card.theirs, colors.rose)
    }
}

private fun DrawScope.at(
    center: Offset,
    width: Float,
    painter: VectorPainter,
    color: Color,
) = translate(center.x - width / 2, center.y - width / 2) {
    with(painter) { draw(Size(width, width), colorFilter = ColorFilter.tint(color)) }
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
            .semantics(mergeDescendants = true) { contentDescription = label }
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
