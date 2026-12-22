package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveBrushes
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.R
import com.hypergrapher.flove.core.designsystem.floveGlow
import com.hypergrapher.flove.core.designsystem.pressScale
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.model.games.GameType

/** A tap on a whole card: it gives a little, and has no ripple. */
@Composable
internal fun Modifier.cardClick(
    onClick: () -> Unit,
    role: Role = Role.Button,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return this
        .pressScale(interaction)
        .clickable(interaction, indication = null, role = role, onClick = onClick)
}

private const val DIM_ALPHA = 0.32f

/** The rail of types snaps to this. */
val GameTypeCardWidth = 176.dp

/**
 * A game type on Explore (mockup `.typecard`): background, animated mark, area, name, one line and the depth bar.
 * [dimmed] is a type outside the chosen mood: it stays in place and still opens.
 */
@Composable
fun GameTypeCard(
    type: GameType,
    area: String,
    name: String,
    line: String,
    lightLabel: String,
    deepLabel: String,
    footerStart: String,
    footerEnd: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    animate: Boolean = true,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(26.dp)
    val fade by animateFloatAsState(if (dimmed) DIM_ALPHA else 1f, tween(FloveMotion.MEDIUM), label = "dim")
    Box(
        modifier
            .graphicsLayer { alpha = fade }
            .cardClick(onClick)
            .width(GameTypeCardWidth)
            .heightIn(min = 258.dp)
            .clip(shape)
            .border(1.dp, type.color.copy(alpha = 0.32f), shape),
        propagateMinConstraints = true,
    ) {
        val art = "type-" + type.key.replace('_', '-')
        ArtBackground(art, type.color, Modifier.matchParentSize())
        SpreadColumn(Modifier.fillMaxWidth().heightIn(min = 258.dp).padding(14.dp), {
            Box(Modifier.fillMaxWidth().padding(top = 6.dp).height(72.dp), contentAlignment = Alignment.Center) {
                if (!hasArt(art)) TypeMark(type, animate = animate && !dimmed)
            }
            Text(
                area.uppercase(),
                Modifier.padding(top = 14.dp),
                style = FloveTheme.type.eyebrow.copy(letterSpacing = FloveTheme.type.tiny.letterSpacing),
                color = type.color,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(name, Modifier.padding(top = 3.dp), style = FloveTheme.type.cardTitle, color = c.text)
            Text(line, Modifier.padding(top = 4.dp), style = FloveTheme.type.caption, color = c.text2)
        }) {
            DepthBar(type.depthRange, type.color, lightLabel, deepLabel)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(footerStart, style = FloveTheme.type.mood, color = c.text2, maxLines = 1)
                Text(footerEnd, style = FloveTheme.type.mood, color = c.text2, maxLines = 1)
            }
        }
    }
}

/**
 * [top] at the top and [bottom] at the bottom of whatever height the card gets; the card is never taller than it needs
 * to be. A weighted spacer would fill the whole page instead.
 */
@Composable
private fun SpreadColumn(
    modifier: Modifier,
    top: @Composable ColumnScope.() -> Unit,
    bottom: @Composable ColumnScope.() -> Unit,
) = Column(modifier, verticalArrangement = Arrangement.SpaceBetween) {
    Column(content = top)
    Column(Modifier.padding(top = 10.dp), content = bottom)
}

/** How much of a deck we have played: a thin bar that fills once, with its words under it. */
@Composable
fun SeenBar(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val animate = rememberAnimationsEnabled()
    val shown by animateFloatAsState(
        fraction.coerceIn(0f, 1f),
        tween(if (animate) GameMotion.BAR else 0, easing = Standard),
        label = "seen",
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape)
            .background(FloveTheme.colors.fillSoft),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(shown)
                .clip(CircleShape)
                .background(color),
        )
    }
}

/** Small peach crown on a premium deck that is still locked. */
@Composable
fun CrownBadge(
    description: String,
    modifier: Modifier = Modifier,
) {
    val peach = FloveTheme.colors.peach
    Box(
        modifier
            .size(26.dp)
            .background(peach.copy(alpha = 0.16f).over(FloveTheme.colors.card), CircleShape)
            .border(1.dp, peach.copy(alpha = 0.4f), CircleShape)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(FloveIcons.Crown, null, Modifier.size(13.dp), tint = GameColors.peachText) }
}

@Composable
fun NewBadge(
    text: String,
    modifier: Modifier = Modifier,
) = Text(
    text,
    modifier.background(FloveTheme.colors.rose, CircleShape).padding(horizontal = 7.dp, vertical = 3.dp),
    style = FloveTheme.type.badge,
    color = FloveTheme.colors.onAccent,
    maxLines = 1,
)

/** The old card images that decorate three decks until every deck has its own background (§12). */
private fun decoration(artKey: String?): Int? =
    when (artKey) {
        "deck-little-things" -> R.drawable.card_asset_3
        "deck-warm-up-to-real" -> R.drawable.card_asset_2
        "deck-closer-with-care" -> R.drawable.card_asset_1
        else -> null
    }

/** What a deck card and a deck page show. */
@androidx.compose.runtime.Immutable
data class DeckLook(
    val type: GameType,
    val typeName: String,
    val title: String,
    val description: String,
    val artKey: String?,
    val seenFraction: Float,
    val seenLabel: String,
    val depthLabel: String,
    /** Read out for the crown; null when the deck is open to us. */
    val lockedLabel: String? = null,
    /** "New" on a deck added in the last weeks; null hides it. */
    val newLabel: String? = null,
)

/** A deck in the grid of Explore (mockup `.deck`): the type's colour on top, what it is about, how much is seen. */
@Composable
fun DeckCard(
    deck: DeckLook,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val color = deck.type.color
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier
            .cardClick(onClick)
            .heightIn(min = 168.dp)
            .clip(shape)
            .background(c.card)
            .border(1.dp, c.line, shape),
        propagateMinConstraints = true,
    ) {
        DeckBackdrop(deck, Modifier.matchParentSize())
        val hasImage = !hasArt(deck.artKey) && decoration(deck.artKey) != null
        SpreadColumn(Modifier.fillMaxWidth().heightIn(min = 168.dp).padding(14.dp), {
            Text(
                deck.typeName.uppercase(),
                Modifier.padding(top = 6.dp, end = 30.dp),
                style = FloveTheme.type.eyebrow.copy(letterSpacing = FloveTheme.type.tiny.letterSpacing),
                color = color,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                deck.title,
                Modifier.padding(top = 4.dp),
                style = FloveTheme.type.cardName,
                color = c.text,
                maxLines = 2,
            )
            Text(
                deck.depthLabel,
                Modifier.padding(top = 3.dp, end = if (hasImage) 38.dp else 0.dp),
                style = FloveTheme.type.mood,
                color = c.text2,
            )
            Text(
                deck.description,
                Modifier.padding(top = 5.dp, end = if (hasImage) 38.dp else 0.dp),
                style = FloveTheme.type.mood.copy(fontWeight = FloveTheme.type.body.fontWeight),
                color = c.text2,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }) {
            SeenBar(deck.seenFraction, color)
            Text(
                deck.seenLabel,
                Modifier.padding(top = 6.dp),
                style = FloveTheme.type.mood,
                color = c.text2,
                maxLines = 2,
            )
        }
        Box(Modifier.matchParentSize().padding(12.dp), contentAlignment = Alignment.TopEnd) {
            when {
                deck.lockedLabel != null -> CrownBadge(deck.lockedLabel)
                deck.newLabel != null -> NewBadge(deck.newLabel)
            }
        }
    }
}

/** Behind the text of a [DeckCard]: its image, or a soft light and one of the three old card images. */
@Composable
private fun DeckBackdrop(
    deck: DeckLook,
    modifier: Modifier = Modifier,
) {
    val color = deck.type.color
    val typeArt = "type-" + deck.type.key.replace('_', '-')
    Box(modifier) {
        if (hasArt(deck.artKey) || hasArt(typeArt)) {
            ArtBackground(deck.artKey, color, Modifier.matchParentSize(), ArtScrim.Start, fallbackKey = typeArt)
        } else {
            Box(Modifier.matchParentSize().background(Glow(color.copy(alpha = 0.10f), 1f, 1f, 1f, 0.8f)))
            decoration(deck.artKey)?.let {
                Image(
                    painterResource(it),
                    null,
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 16.dp, y = (-40).dp)
                        .size(66.dp)
                        .rotate(8f),
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(4.dp).background(color.copy(alpha = 0.85f)))
    }
}

/** A deck on its type's page, with its two actions (mockup `.bigdeck`). */
@Composable
fun BigDeckCard(
    deck: DeckLook,
    pills: List<String>,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable ColumnScope.() -> Unit,
) {
    val c = FloveTheme.colors
    val color = deck.type.color
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier
            .fillMaxWidth()
            .cardClick(onOpen)
            .clip(shape)
            .border(1.dp, color.copy(alpha = 0.28f), shape),
    ) {
        ArtBackground(deck.artKey, color, Modifier.matchParentSize(), ArtScrim.Start, ArtGlow.TopEnd)
        if (!hasArt(deck.artKey)) {
            decoration(deck.artKey)?.let {
                Image(
                    painterResource(it),
                    null,
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = 14.dp)
                        .size(78.dp)
                        .rotate(8f),
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(FloveTheme.spacing.s4)) {
            val hasImage = decoration(deck.artKey) != null
            Column(Modifier.padding(end = if (hasImage) 84.dp else 36.dp)) {
                Text(deck.title, style = FloveTheme.type.cardTitle, color = c.text)
                Text(deck.description, Modifier.padding(top = 4.dp), style = FloveTheme.type.small, color = c.text2)
            }
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(
                Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) { pills.forEach { SmallPill(it) } }
            SeenBar(deck.seenFraction, color, Modifier.padding(top = 14.dp))
            Text(
                deck.seenLabel,
                Modifier.padding(top = 6.dp, bottom = 14.dp),
                style = FloveTheme.type.mood,
                color = c.text2,
            )
            actions()
        }
        if (deck.lockedLabel != null) {
            CrownBadge(deck.lockedLabel, Modifier.align(Alignment.TopEnd).padding(14.dp))
        }
    }
}

/** 24 dp information pill on a deck: "30 prompts", "Light". */
@Composable
fun SmallPill(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val c = FloveTheme.colors
    Row(
        modifier
            .heightIn(min = 24.dp)
            .background(c.fillFaint, CircleShape)
            .border(1.dp, c.line, CircleShape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(12.dp), tint = c.text3)
        Text(text, style = FloveTheme.type.mood, color = c.text2, maxLines = 1)
    }
}

/** What the hero card of Explore says; the envelopes seal what the partner already answered. */
@Composable
fun MoveHero(
    eyebrow: String,
    title: String,
    text: String,
    button: String,
    faces: CoupleFaces,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonVariant: FloveButtonVariant = FloveButtonVariant.Primary,
    seal: ImageVector = FloveIcons.Lock,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier
            .fillMaxWidth()
            .floveGlow(c.rose, shape, alpha = 0.4f)
            .cardClick(onClick)
            .heightIn(min = 196.dp)
            .clip(shape)
            .border(1.dp, c.amber.copy(alpha = 0.35f), shape),
    ) {
        ArtBackground("explore-move", c.rose, Modifier.matchParentSize(), ArtScrim.Start, ArtGlow.Hero)
        if (!hasArt("explore-move")) {
            SealedCards(faces, seal, Modifier.align(Alignment.TopEnd).padding(top = 36.dp, end = 16.dp))
        }
        Column(Modifier.padding(FloveTheme.spacing.s5).padding(end = 128.dp)) {
            Text(eyebrow.uppercase(), style = FloveTheme.type.eyebrow, color = GameColors.amberText)
            Text(title, Modifier.padding(top = 10.dp), style = FloveTheme.type.prompt, color = c.text)
            Text(text, Modifier.padding(top = 6.dp), style = FloveTheme.type.small, color = c.text2)
            Spacer(Modifier.height(FloveTheme.spacing.s4))
            FloveButton(button, onClick, size = FloveButtonSize.Small, variant = buttonVariant)
        }
    }
}

/** Two face-down cards held together by a warm seal; they breathe slowly (mockup `.env`). */
@Composable
private fun SealedCards(
    faces: CoupleFaces,
    seal: ImageVector,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    var visible by remember { mutableStateOf(false) }
    val phase = rememberLoop(ENVELOPE_LOOP, visible && rememberAnimationsEnabled())
    val lift = { keyframe(phase.floatValue, Standard, 0f to 0f, 0.5f to 1f, 1f to 0f) }
    Box(modifier.size(118.dp, 128.dp).onVisible { visible = it }) {
        SealedCard(
            { PartnerFace(faces, AvatarSize.Sm) },
            c.violet2,
            AngledGradient(160f, listOf(0f to GameColors.envelopeViolet, 1f to c.card)),
            c.violetLine,
            Modifier.offset(y = 16.dp).graphicsLayer {
                rotationZ = -12f - 4f * lift()
                translationX = -4.dp.toPx() * lift()
                translationY = -6.dp.toPx() * lift()
            },
        )
        SealedCard(
            { MyFace(faces, AvatarSize.Sm) },
            c.roseIcon,
            AngledGradient(160f, listOf(0f to GameColors.envelopeRose, 1f to c.card)),
            c.roseLine,
            Modifier.align(Alignment.TopEnd).offset(y = 4.dp).graphicsLayer {
                rotationZ = 10f + 4f * lift()
                translationX = 4.dp.toPx() * lift()
                translationY = -8.dp.toPx() * lift()
            },
        )
        Box(
            Modifier
                .offset(x = 40.dp, y = 44.dp)
                .graphicsLayer {
                    val s = 1f + 0.12f * lift()
                    scaleX = s
                    scaleY = s
                }.size(40.dp)
                .background(GameColors.heroBase.copy(alpha = 0.9f), CircleShape)
                .padding(4.dp)
                .background(FloveBrushes.warm, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(seal, null, Modifier.size(16.dp), tint = c.onAccent) }
    }
}

private const val ENVELOPE_LOOP = 4000

@Composable
private fun SealedCard(
    face: @Composable () -> Unit,
    color: Color,
    fill: AngledGradient,
    border: Color,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(FloveTheme.radii.tile)
    // Two faint lines stand for a sealed answer; whose it is shows in the corner.
    Column(
        modifier
            .size(74.dp, 100.dp)
            .clip(shape)
            .background(fill)
            .border(1.dp, border, shape)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        face()
        Spacer(Modifier.weight(1f))
        listOf(1f, 0.6f).forEach { width ->
            Box(
                Modifier
                    .padding(top = 5.dp)
                    .fillMaxWidth(width)
                    .height(4.dp)
                    .background(color.copy(alpha = 0.4f), CircleShape),
            )
        }
    }
}

/** A round in play: both progress rings, the deck, and whose turn it is (mockup `.inplay`). */
@Composable
fun InPlayCard(
    type: GameType,
    title: String,
    status: AnnotatedString,
    mine: Float,
    partner: Float,
    progressDescription: String,
    myTurn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier
            .cardClick(onClick)
            .width(218.dp)
            .clip(shape)
            .background(if (myTurn) tintedCard(c.rose, 0.14f, c.card, 0.6f) else tintedCard(c.card, 1f, c.card))
            .border(1.dp, if (myTurn) c.roseLine else c.line, shape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DuoProgressRing(type, mine, partner, progressDescription)
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = FloveTheme.type.cardName,
                color = c.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(status, Modifier.padding(top = 3.dp), style = FloveTheme.type.caption, color = c.text2, maxLines = 2)
        }
    }
}

/** A mint dot that sends out a ring every 1.8 s while someone is here. */
@Composable
fun LiveDot(modifier: Modifier = Modifier) {
    val mint = FloveTheme.colors.mint
    var visible by remember { mutableStateOf(false) }
    val phase = rememberLoop(GameMotion.LIVE_PULSE, visible && rememberAnimationsEnabled(), rest = 0f)
    Box(
        modifier.size(9.dp).onVisible { visible = it }.drawBehind {
            val p = phase.floatValue
            drawCircle(mint.copy(alpha = 0.55f * (1f - p)), size.minDimension / 2 + 10.dp.toPx() * p)
            drawCircle(mint)
        },
    )
}

/** The partner is here (mockup `.presence`). [onPlay] is null when there is nothing to play together. */
@Composable
fun PresenceStrip(
    text: AnnotatedString,
    playLabel: String,
    onPlay: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(c.mint.copy(alpha = 0.07f))
            .border(1.dp, c.mint.copy(alpha = 0.25f), RoundedCornerShape(26.dp))
            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp)
            .heightIn(min = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LiveDot()
        Text(text, Modifier.weight(1f), style = FloveTheme.type.small, color = c.text2)
        if (onPlay != null) {
            FloveButton(
                playLabel,
                onPlay,
                size = FloveButtonSize.Small,
                variant = FloveButtonVariant.Tonal,
                leadingIcon = FloveIcons.Zap,
            )
        }
    }
}

/** The 44 dp tile behind a small mark in lists (mockup `.plate.s`). */
@Composable
fun TypePlate(
    type: GameType,
    modifier: Modifier = Modifier,
    animate: Boolean = false,
) {
    val shape = RoundedCornerShape(FloveTheme.radii.tile)
    Box(
        modifier.size(44.dp).glowSurface(
            shape,
            type.color.copy(alpha = 0.09f).over(FloveTheme.colors.card),
            type.color.copy(alpha = 0.36f),
            Glow(type.color.copy(alpha = 0.34f), 0.3f, 0.2f, 0.8f, 0.8f),
        ),
        contentAlignment = Alignment.Center,
    ) { TypeMark(type, size = 36.dp, animate = animate) }
}

/** Fades and lifts a card in with a small overshoot, 60 ms after the one before it (mockup `cardIn`). */
fun Modifier.cardIn(
    index: Int = 0,
    key: Any? = Unit,
): Modifier =
    composed {
        val animate = rememberAnimationsEnabled()
        val progress =
            remember(key) {
                androidx.compose.animation.core
                    .Animatable(if (animate) 0f else 1f)
            }
        androidx.compose.runtime.LaunchedEffect(key) {
            progress.animateTo(
                1f,
                tween(GameMotion.CARD_IN, index * GameMotion.CARD_STAGGER, GameMotion.spring),
            )
        }
        graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * 24.dp.toPx()
            val s = 0.96f + 0.04f * p
            scaleX = s
            scaleY = s
        }
    }
