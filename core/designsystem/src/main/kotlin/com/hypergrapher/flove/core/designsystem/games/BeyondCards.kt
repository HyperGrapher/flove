package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.cardClick
import com.hypergrapher.flove.core.designsystem.glowSurface
import com.hypergrapher.flove.core.designsystem.style
import kotlin.math.min

// Explore's extras: the four doors of "Beyond games" and the weekly check-in card (docs/design/13-explore-games.md §9).

/** What a door of "Beyond games" shows; [art] is its background's name in `art/README.md`. */
@Immutable
data class BeyondLook(
    val title: String,
    val line: String,
    val scene: Scene,
    val color: Color,
    val art: String,
    /** A short word that something waits here ("3 matches"); null hides it. */
    val badge: String? = null,
)

/** One door of "Beyond games" (mockup `.bcard`): its picture breathes over a light in its own colour. */
@Composable
fun BeyondTile(
    look: BeyondLook,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.card)
    Box(
        modifier
            .cardClick(onClick)
            .heightIn(min = 168.dp)
            .glowSurface(
                shape,
                c.card,
                look.color.copy(alpha = 0.34f),
                Glow(look.color.copy(alpha = 0.26f), 0.85f, 0f, 1.2f, 0.9f),
                Glow(c.violet.copy(alpha = 0.10f), 0f, 1f, 0.9f, 0.7f),
            ),
        propagateMinConstraints = true,
    ) {
        if (hasArt(look.art)) ArtBackground(look.art, look.color, Modifier.matchParentSize(), ArtScrim.Bottom)
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (hasArt(look.art)) Spacer(Modifier.height(SceneSize)) else SceneArt(look.scene, size = SceneSize)
            Spacer(Modifier.weight(1f))
            Text(look.title, style = FloveTheme.type.cardName, color = c.text)
            Text(look.line, style = FloveTheme.type.caption, color = c.text2)
        }
        if (look.badge != null) {
            Box(Modifier.padding(12.dp), contentAlignment = Alignment.TopEnd) { NewBadge(look.badge) }
        }
    }
}

private val SceneSize = 78.dp

/** A door over the full width: the words on the left, the picture on the right, like [CheckInCard]. */
@Composable
fun BeyondWideTile(
    look: BeyondLook,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    Box(
        modifier
            .fillMaxWidth()
            .cardClick(onClick)
            .glowSurface(
                RoundedCornerShape(FloveTheme.radii.card),
                c.card,
                look.color.copy(alpha = 0.34f),
                Glow(look.color.copy(alpha = 0.24f), 1f, 0f, 0.8f, 1.2f),
                Glow(c.violet.copy(alpha = 0.10f), 0f, 1f, 0.7f, 0.9f),
            ),
    ) {
        if (hasArt(look.art)) ArtBackground(look.art, look.color, Modifier.matchParentSize(), ArtScrim.Start)
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (look.badge != null) NewBadge(look.badge)
                Text(look.title, style = FloveTheme.type.cardName, color = c.text)
                Text(look.line, style = FloveTheme.type.caption, color = c.text2)
            }
            if (!hasArt(look.art)) SceneArt(look.scene, size = SceneSize)
        }
    }
}

/** The weekly check-in as a wide card: who has answered shows on the faces (mockup `m16-check-in.html`). */
@Composable
fun CheckInCard(
    eyebrow: String,
    title: String,
    line: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    faces: @Composable () -> Unit = {},
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.cardLarge)
    Box(
        modifier
            .fillMaxWidth()
            .cardClick(onClick)
            .glowSurface(
                shape,
                c.card,
                c.mint.copy(alpha = 0.36f),
                Glow(c.mint.copy(alpha = 0.24f), 1f, 0f, 0.9f, 1.2f),
                Glow(c.violet.copy(alpha = 0.14f), 0f, 1f, 0.7f, 0.9f),
            ),
    ) {
        if (hasArt(CHECK_IN_ART)) ArtBackground(CHECK_IN_ART, c.mint, Modifier.matchParentSize(), ArtScrim.Start)
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(eyebrow.uppercase(), style = FloveTheme.type.eyebrow, color = c.mintText)
                Text(title, style = FloveTheme.type.cardTitle, color = c.text)
                Text(line, style = FloveTheme.type.small, color = c.text2)
                Box(Modifier.padding(top = 4.dp)) { faces() }
            }
            if (!hasArt(CHECK_IN_ART)) SceneArt(Scene.Bubbles, size = 96.dp)
        }
    }
}

private const val CHECK_IN_ART = "checkin"

/** Both faces with a tick on whoever has answered; the other one waits, dimmed. */
@Composable
fun AnsweredFaces(
    faces: CoupleFaces,
    mine: Boolean,
    partner: Boolean,
    description: String,
    modifier: Modifier = Modifier,
    size: AvatarSize = AvatarSize.Sm,
) = Row(
    modifier.clearAndSetSemantics { contentDescription = description },
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    Ticked(mine) { MyFace(faces, size, it) }
    Ticked(partner) { PartnerFace(faces, size, it) }
}

@Composable
private fun Ticked(
    done: Boolean,
    face: @Composable (Modifier) -> Unit,
) {
    val c = FloveTheme.colors
    Box {
        face(Modifier.graphicsLayer { alpha = if (done) 1f else 0.45f })
        if (done) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 4.dp, y = 4.dp)
                    .size(16.dp)
                    .background(c.mint, CircleShape)
                    .border(2.dp, c.card, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(FloveIcons.Check, null, Modifier.size(9.dp), tint = GameColors.ink) }
        }
    }
}
