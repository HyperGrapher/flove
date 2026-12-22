package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.HeartFilled
import com.hypergrapher.flove.core.designsystem.Standard
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.glowSurface
import com.hypergrapher.flove.core.designsystem.keyframe
import com.hypergrapher.flove.core.designsystem.onVisible
import com.hypergrapher.flove.core.designsystem.over
import com.hypergrapher.flove.core.designsystem.pressScale
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.rememberLoop
import com.hypergrapher.flove.core.designsystem.tintedCard

private const val HALF_TURN = 180f
private const val QUARTER_TURN = 90f

/**
 * A card that turns over once (docs/design/13-explore-games.md §11: 850 ms). Only the side facing us is composed for
 * touch and TalkBack. With "remove animations" the sides cross-fade by simply swapping. [angle] pins a frame.
 */
@Composable
fun FlipCard(
    flipped: Boolean,
    front: @Composable () -> Unit,
    back: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    angle: Float? = null,
) {
    val animate = rememberAnimationsEnabled()
    val turn by animateFloatAsState(
        if (flipped) HALF_TURN else 0f,
        tween(if (animate) GameMotion.FLIP else 0, easing = Standard),
        label = "flip",
    )
    val at = angle ?: turn
    Box(
        modifier.graphicsLayer {
            rotationY = at
            cameraDistance = CAMERA * density
            // The card leaves the page a little while it turns.
            val lift = 1f - kotlin.math.abs(at - QUARTER_TURN) / QUARTER_TURN
            scaleX = 1f + 0.03f * lift
            scaleY = scaleX
        },
    ) {
        if (at <= QUARTER_TURN) front() else Box(Modifier.graphicsLayer { rotationY = HALF_TURN }) { back() }
    }
}

/** The closed side: the question, both of us, and "Tap to flip together". Without [onFlip] it only waits. */
@Composable
fun RevealFront(
    question: String,
    tapLabel: String,
    faces: CoupleFaces,
    color: Color,
    onFlip: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    var visible by remember { mutableStateOf(false) }
    val breathe = rememberLoop(BREATHE, visible && rememberAnimationsEnabled(), rest = 0.5f)
    val shape = RoundedCornerShape(FloveTheme.radii.x2l)
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = 330.dp)
            .onVisible { visible = it }
            .glowSurface(
                shape,
                c.card,
                color.copy(alpha = 0.4f),
                Glow(color.copy(alpha = 0.3f), 0.5f, 0.3f, 0.8f, 0.6f),
            ).drawBehind {
                // Diagonal stripes, like the back of a playing card.
                clipRect {
                    val step = 20.dp.toPx()
                    var x = -size.height
                    while (x < size.width) {
                        drawLine(
                            Color.White.copy(alpha = 0.025f),
                            Offset(x, size.height),
                            Offset(x + size.height, 0f),
                            step / 2.8f,
                        )
                        x += step * 1.41f
                    }
                }
            }.then(if (onFlip != null) Modifier.clickable(role = Role.Button, onClick = onFlip) else Modifier)
            .padding(FloveTheme.spacing.s5),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Row(Modifier.padding(start = 14.dp)) {
            MyFace(faces, AvatarSize.Lg)
            PartnerFace(faces, AvatarSize.Lg, Modifier.offset(x = (-14).dp))
        }
        Text(question, style = FloveTheme.type.option, color = c.text, textAlign = TextAlign.Center)
        Row(
            Modifier.graphicsLayer {
                val p = keyframe(breathe.floatValue, Standard, 0f to 0f, 0.5f to 1f, 1f to 0f)
                alpha = 0.6f + 0.4f * p
                scaleX = 1f + 0.05f * p
                scaleY = scaleX
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(FloveIcons.Sparkles, null, Modifier.size(16.dp), tint = color)
            Text(tapLabel, style = FloveTheme.type.label, color = color)
        }
    }
}

private const val BREATHE = 2000

/** What a prompt turned out to be. A miss is something new, never a mistake (§14). */
enum class VerdictTone { Match, Close, New, Fun }

@Composable
fun VerdictPill(
    text: String,
    tone: VerdictTone,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val c = FloveTheme.colors
    val pink = Color(0xFFF472B6)
    val (color, content) =
        when (tone) {
            VerdictTone.Match -> c.rose to c.roseText
            VerdictTone.Close -> c.amber to GameColors.amberText
            VerdictTone.New -> c.violet2 to c.violetText
            VerdictTone.Fun -> pink to GameColors.pinkText
        }
    val mark =
        icon ?: when (tone) {
            VerdictTone.Match -> FloveIcons.HeartFilled
            VerdictTone.Close -> FloveIcons.Heart
            VerdictTone.New -> FloveIcons.Sparkles
            VerdictTone.Fun -> FloveIcons.PartyPopper
        }
    Row(
        modifier
            .heightIn(min = 28.dp)
            .background(color.copy(alpha = 0.15f), CircleShape)
            .border(1.dp, color.copy(alpha = 0.4f), CircleShape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(mark, null, Modifier.size(14.dp), tint = content)
        Text(text, style = FloveTheme.type.pill.copy(fontWeight = FloveTheme.type.title.fontWeight), color = content)
    }
}

/** One answer on the open side: whose it is and what it says. */
@androidx.compose.runtime.Immutable
data class RevealAnswer(
    val label: String,
    val value: String,
    val mine: Boolean,
    /** Both of us said the same here. */
    val hit: Boolean = false,
    val icon: ImageVector? = null,
)

/** The open side of a card: verdict, question, the answers in pairs, a hint to talk about, and what I can do. */
@Composable
fun RevealBack(
    question: String,
    verdicts: @Composable () -> Unit,
    answers: List<RevealAnswer>,
    faces: CoupleFaces,
    modifier: Modifier = Modifier,
    hint: String? = null,
    actions: @Composable () -> Unit,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.x2l)
    val hit = answers.any { it.hit }
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = 330.dp)
            .glowSurface(
                shape,
                c.card,
                if (hit) c.roseLine else c.line2,
                Glow((if (hit) c.rose else c.violet).copy(alpha = 0.16f), 0f, 0f, 1.1f, 0.7f),
            ).padding(FloveTheme.spacing.s5),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            verdicts()
            Text(
                question,
                Modifier.padding(top = 10.dp).semantics { heading() },
                style = FloveTheme.type.label.copy(fontWeight = FloveTheme.type.section.fontWeight),
                color = c.text2,
            )
            RevealAnswers(answers, faces, Modifier.padding(top = 14.dp))
            if (hint != null) HintLine(hint, Modifier.padding(top = 12.dp))
        }
        Box(Modifier.padding(top = 14.dp)) { actions() }
    }
}

/** Answers appear while the card is still turning toward us. */
private const val ANSWER_DELAY = 4

/** What we each said, side by side: mine on the left, the partner's on the right. */
@Composable
fun RevealAnswers(
    answers: List<RevealAnswer>,
    faces: CoupleFaces,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    answers.chunked(2).forEachIndexed { row, pair ->
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            pair.forEachIndexed { i, answer ->
                AnswerBox(answer, faces, Modifier.weight(1f).fillMaxHeight().cardIn(row * 2 + i + ANSWER_DELAY))
            }
        }
    }
}

@Composable
fun AnswerBox(
    answer: RevealAnswer,
    faces: CoupleFaces,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(18.dp)
    val color = if (answer.mine) c.violet2 else c.rose
    Column(
        modifier
            .semantics(mergeDescendants = true) {}
            .clip(shape)
            .background(
                if (answer.hit) tintedCard(c.rose, 0.18f, c.card, 1f) else tintedCard(color, 0.09f, c.card, 0.8f),
            ).border(1.dp, if (answer.hit) c.roseLine else c.line, shape)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (answer.mine) MyFace(faces, AvatarSize.Xs) else PartnerFace(faces, AvatarSize.Xs)
            Text(answer.label, style = FloveTheme.type.mood, color = c.text3)
        }
        Row(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (answer.icon != null) {
                Icon(
                    answer.icon,
                    null,
                    Modifier.padding(top = 2.dp).size(16.dp),
                    tint = if (answer.mine) c.violet2 else c.roseIcon,
                )
            }
            Text(answer.value, style = FloveTheme.type.cardName, color = c.text)
        }
    }
}

/** A question to take further, under the answers. */
@Composable
fun HintLine(
    text: String,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .background(c.violet.copy(alpha = 0.09f), RoundedCornerShape(FloveTheme.radii.tile))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(FloveIcons.MessageCircleHeart, null, Modifier.padding(top = 1.dp).size(15.dp), tint = c.violet2)
        Text(text, style = FloveTheme.type.caption, color = c.text2)
    }
}

/** The four reactions to a revealed prompt; [key] is what the server stores. */
enum class GameReaction(
    val key: String,
    val icon: ImageVector,
) {
    Love("love", FloveIcons.Heart),
    Laugh("laugh", FloveIcons.Laugh),
    Wow("wow", FloveIcons.Sparkles),
    Proud("proud", FloveIcons.Medal),
    ;

    companion object {
        fun fromKey(key: String?): GameReaction? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Reactions and "Tell me more". My reaction is lit; the partner's shows as their small avatar on it. Tapping mine
 * again takes it back.
 */
@Composable
fun ReactionBar(
    mine: GameReaction?,
    partner: GameReaction?,
    onReact: (GameReaction) -> Unit,
    label: @Composable (GameReaction) -> String,
    tellLabel: String,
    onTell: () -> Unit,
    faces: CoupleFaces,
    modifier: Modifier = Modifier,
    partnerPicked: String = "",
) {
    val c = FloveTheme.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GameReaction.entries.forEach { reaction ->
                val on = reaction == mine
                val name = label(reaction)
                val interaction = remember { MutableInteractionSource() }
                val pop by animateFloatAsState(
                    if (on) 1.05f else 1f,
                    tween(if (rememberAnimationsEnabled()) FloveMotion.MEDIUM else 0, easing = GameMotion.spring),
                    label = "react",
                )
                Box(Modifier.weight(1f)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = pop
                                scaleY = pop
                            }.pressScale(interaction)
                            .clip(CircleShape)
                            .background(if (on) c.roseSoft else c.fillFaint)
                            .border(1.dp, if (on) c.roseLine else c.line2, CircleShape)
                            .clickable(interaction, null, role = Role.Button) { onReact(reaction) }
                            .semantics {
                                contentDescription = name
                                if (reaction == partner) stateDescription = partnerPicked
                            }.height(42.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (on && reaction == GameReaction.Love) FloveIcons.HeartFilled else reaction.icon,
                            null,
                            Modifier.size(18.dp),
                            tint = if (on) c.roseText else c.text2,
                        )
                    }
                    if (reaction == partner) {
                        PartnerFace(
                            faces,
                            AvatarSize.Xs,
                            Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-8).dp).graphicsLayer {
                                scaleX = 0.75f
                                scaleY = 0.75f
                            },
                        )
                    }
                }
            }
        }
        TellMore(tellLabel, onTell)
    }
}

@Composable
private fun TellMore(
    label: String,
    onClick: () -> Unit,
) {
    val c = FloveTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(interaction)
            .height(42.dp)
            .clip(CircleShape)
            .background(c.violetSoft)
            .border(1.dp, c.violetLine, CircleShape)
            .clickable(interaction, null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Icon(FloveIcons.MessageCircle, null, Modifier.size(16.dp), tint = c.violetText)
        Text(label, style = FloveTheme.type.pill, color = c.violetText, maxLines = 1)
    }
}

/** Where we are in the reveal: the current card is long, the ones where we matched stay rose (mockup `.rvdots`). */
@Composable
fun RevealDots(
    current: Int,
    matched: List<Boolean?>,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    Row(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        matched.forEachIndexed { i, match ->
            val width by animateDpAsState(if (i == current) 22.dp else 7.dp, tween(FloveMotion.MEDIUM), label = "dot")
            Box(
                Modifier.width(width).height(7.dp).background(
                    when {
                        i == current -> color
                        match == true -> c.rose
                        match == false -> c.violet.copy(alpha = 0.7f)
                        else -> Color.White.copy(alpha = 0.15f)
                    },
                    CircleShape,
                ),
            )
        }
    }
}

/** A Deep Talk answer as a speech bubble: mine from the right in violet, the partner's from the left in rose. */
@Composable
fun AnswerBubble(
    text: String,
    name: String,
    mine: Boolean,
    modifier: Modifier = Modifier,
    index: Int = 0,
) {
    val c = FloveTheme.colors
    val shape =
        RoundedCornerShape(
            topStart = 20.dp,
            topEnd = 20.dp,
            bottomStart = if (mine) 20.dp else 6.dp,
            bottomEnd = if (mine) 6.dp else 20.dp,
        )
    val color = if (mine) c.violet else c.rose
    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .align(if (mine) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(start = if (mine) 44.dp else 0.dp, end = if (mine) 0.dp else 44.dp)
                .cardIn(index)
                .clip(shape)
                .background(tintedCard(color, 0.3f, c.bg2, 1f))
                .border(1.dp, if (mine) c.violetLine else c.roseLine, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Text(name, style = FloveTheme.type.mood, color = if (mine) c.violetText else c.roseText)
            Text(text, Modifier.padding(top = 4.dp), style = FloveTheme.type.body, color = c.text)
        }
    }
}

/** The partner's Deep Talk answer before I wrote mine, or a placeholder while they still write. */
@Composable
fun SealedBubble(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    icon: ImageVector = FloveIcons.Lock,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp)
    Row(
        modifier
            .padding(end = 44.dp)
            .clip(shape)
            .background(c.fillFaint)
            .border(1.dp, c.line2, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, Modifier.size(15.dp), tint = c.text3)
        Text(text, style = FloveTheme.type.small, color = c.text2)
    }
}
