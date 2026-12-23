package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AngledGradient
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.GradientText
import com.hypergrapher.flove.core.designsystem.LocalWindowClass
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.glowSurface
import com.hypergrapher.flove.core.designsystem.mix
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.style
import kotlin.collections.List
import kotlin.math.min

// Date ideas: the wish list's swipe with a place to go (mockup `m16-date-ideas.html`).

/** One idea on its card. [hue] picks one of the evening skies, so a deck of many cards does not look like one. */
@Immutable
data class IdeaLook(
    val title: String,
    val text: String,
    val icon: ImageVector,
    val tags: List<String>,
    val hue: Int,
)

/** The skies of the cards and of a match's tile, from the app's own colours. */
@Composable
@ReadOnlyComposable
private fun sky(hue: Int): List<Color> {
    val c = FloveTheme.colors
    val skies =
        listOf(
            listOf(c.indigo, c.nightViolet),
            listOf(c.peach, c.rosePress),
            listOf(c.mint.mix(0.8f, c.bg), c.nightViolet),
            listOf(c.sky, c.nightViolet),
            listOf(c.rose, c.violet),
            listOf(c.amber.mix(0.85f, c.bg), c.rosePress),
        )
    return skies[Math.floorMod(hue, skies.size)]
}

/** The top idea of the deck. Swiping and the three buttons do the same (docs/design/13-explore-games.md §11). */
@Composable
fun IdeaSwiper(
    idea: IdeaLook,
    onSelect: (Consent) -> Unit,
    label: @Composable (Consent) -> String,
    modifier: Modifier = Modifier,
    enterKey: Any = Unit,
    more: Boolean = true,
) {
    val color = sky(idea.hue).first()
    SwipeDeck(
        null,
        onSelect,
        label,
        color,
        modifier,
        enterKey,
        more,
        icons = { if (it == Consent.Maybe) FloveIcons.Bookmark else it.icon },
    ) { move, stamp -> IdeaCard(idea, move, stamp) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdeaCard(
    idea: IdeaLook,
    modifier: Modifier,
    stamp: (@Composable () -> Unit)?,
) {
    val c = FloveTheme.colors
    val compact = LocalWindowClass.current.compact
    val shape = RoundedCornerShape(FloveTheme.radii.x2l)
    val sky = sky(idea.hue)
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .border(1.dp, sky.first().copy(alpha = 0.5f), shape),
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (compact) 128.dp else 190.dp)
                    .clipToBounds()
                    .background(AngledGradient(150f, listOf(0f to sky[0], 1f to sky[1])))
                    .drawBehind {
                        drawRect(Glow(Color.White.copy(alpha = 0.22f), 0.8f, 0.1f, 0.7f, 0.9f))
                        stars(Color.White)
                        // two hills in front of the sky
                        drawCircle(
                            c.bg.copy(alpha = 0.22f),
                            size.width * 0.6f,
                            Offset(
                                size.width * 0.15f,
                                size.height + size.width * 0.42f,
                            ),
                        )
                        drawCircle(
                            c.bg.copy(alpha = 0.32f),
                            size.width * 0.6f,
                            Offset(
                                size.width * 0.85f,
                                size.height + size.width * 0.46f,
                            ),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(if (compact) 72.dp else 92.dp)
                        .background(Color.White.copy(alpha = 0.16f), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(idea.icon, null, Modifier.size(if (compact) 34.dp else 44.dp), tint = Color.White) }
            }
            Column(
                Modifier.heightIn(min = if (compact) 128.dp else 150.dp).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(idea.title, Modifier.semantics { heading() }, style = FloveTheme.type.prompt, color = c.text)
                Text(idea.text, style = FloveTheme.type.small, color = c.text2)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) { idea.tags.forEach { SmallPill(it) } }
            }
        }
        if (stamp != null) Box(Modifier.align(Alignment.TopEnd).padding(20.dp)) { stamp() }
    }
}

/** An idea we both said yes to, with what to do with it. */
@Composable
fun MatchRow(
    idea: IdeaLook,
    note: String,
    modifier: Modifier = Modifier,
    index: Int = 0,
    actions: @Composable () -> Unit,
) {
    val c = FloveTheme.colors
    val sky = sky(idea.hue)
    Column(
        modifier
            .cardIn(index)
            .fillMaxWidth()
            .glowSurface(
                RoundedCornerShape(FloveTheme.radii.xl),
                c.card,
                sky.first().copy(alpha = 0.34f),
                Glow(sky.first().copy(alpha = 0.18f), 0f, 0f, 1f, 1f),
            ).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .size(52.dp)
                    .background(
                        AngledGradient(150f, listOf(0f to sky[0], 1f to sky[1])),
                        RoundedCornerShape(FloveTheme.radii.lg),
                    ),
                contentAlignment = Alignment.Center,
            ) { Icon(idea.icon, null, Modifier.size(24.dp), tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text(idea.title, style = FloveTheme.type.label, color = c.text)
                Text(note, style = FloveTheme.type.caption, color = c.text2)
            }
        }
        actions()
    }
}

/**
 * "It's a match", over the whole screen: both of us come together, the hearts fly, and the idea stands under it
 * (mockup `.match`). [frame] pins the burst for the gallery and tests.
 */
@Composable
fun MatchMoment(
    title: String,
    text: String,
    faces: CoupleFaces,
    modifier: Modifier = Modifier,
    frame: Float? = null,
    actions: @Composable ColumnScope.() -> Unit,
) {
    val c = FloveTheme.colors
    val animate = rememberAnimationsEnabled()
    val meet = remember { Animatable(if (animate && frame == null) 0f else 1f) }
    var burst by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        burst = 1
        meet.animateTo(1f, tween(MEET, easing = GameMotion.spring))
    }
    Box(
        modifier
            .fillMaxSize()
            // nothing under it takes a tap
            .pointerInput(Unit) { detectTapGestures {} }
            .background(c.bg.copy(alpha = 0.93f))
            .background(Glow(c.rose.copy(alpha = 0.34f), 0.5f, 0.36f, 0.9f, 0.45f))
            .background(Glow(c.violet.copy(alpha = 0.22f), 0.5f, 0.6f, 1f, 0.4f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(FloveTheme.spacing.s8),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            Row(Modifier.clearAndSetSemantics {}) {
                MyFace(
                    faces,
                    AvatarSize.Xl,
                    Modifier.graphicsLayer {
                        translationX = -(1f - meet.value) * 140.dp.toPx() + 8.dp.toPx()
                        rotationZ = -18f * (1f - meet.value) - 5f
                    },
                )
                PartnerFace(
                    faces,
                    AvatarSize.Xl,
                    Modifier.graphicsLayer {
                        translationX = (1f - meet.value) * 140.dp.toPx() - 8.dp.toPx()
                        rotationZ = 18f * (1f - meet.value) + 5f
                    },
                )
            }
            GradientText(
                title,
                Modifier.semantics { heading() },
                FloveTheme.type.hero.copy(textAlign = TextAlign.Center),
            )
            Text(text, style = FloveTheme.type.body, color = c.text2, textAlign = TextAlign.Center)
            Spacer(Modifier.height(FloveTheme.spacing.s2))
            actions()
        }
        ParticleBurst(
            ParticleKind.Hearts,
            burst,
            origin = Offset(0.5f, 0.36f),
            startDelayMillis = MEET / 2L,
            frame = frame,
        )
    }
}

private const val MEET = 700
