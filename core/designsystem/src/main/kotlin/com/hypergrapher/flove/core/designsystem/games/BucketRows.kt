package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.LocalWindowClass
import com.hypergrapher.flove.core.designsystem.ProgressRing
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.Standard
import com.hypergrapher.flove.core.designsystem.glowSurface
import com.hypergrapher.flove.core.designsystem.over
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.style

// Our bucket list (mockup `m16-bucket-list.html`).

/** How far we are: the ring and the picture, on a mint light. */
@Composable
fun BucketHero(
    eyebrow: String,
    title: String,
    done: Int,
    total: Int,
    percent: String,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val target = if (total == 0) 0f else done / total.toFloat()
    val animate = rememberAnimationsEnabled()
    var started by remember { mutableStateOf(!animate) }
    LaunchedEffect(Unit) { started = true }
    val shown by animateFloatAsState(
        if (started) target else 0f,
        tween(if (animate) GameMotion.BAR else 0, easing = Standard),
        label = "done",
    )
    val shape = RoundedCornerShape(FloveTheme.radii.x2l)
    Box(
        modifier
            .fillMaxWidth()
            .glowSurface(
                shape,
                c.card,
                c.mint.copy(alpha = 0.38f),
                Glow(c.mint.copy(alpha = 0.26f), 1f, 0f, 1f, 1.1f),
                Glow(c.violet.copy(alpha = 0.14f), 0f, 1f, 0.8f, 0.8f),
            ),
    ) {
        if (hasArt(BUCKET_ART)) ArtBackground(BUCKET_ART, c.mint, Modifier.matchParentSize(), ArtScrim.Start)
        Row(
            Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ProgressRing(shown, size = 78.dp, stroke = 8.dp) {
                Text(percent, style = FloveTheme.type.cardTitle, color = c.text)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(eyebrow.uppercase(), style = FloveTheme.type.eyebrow, color = c.mintText)
                Text(title, Modifier.semantics { heading() }, style = FloveTheme.type.heading, color = c.text)
            }
            if (!hasArt(BUCKET_ART) && !LocalWindowClass.current.compact) SceneArt(Scene.Checklist, size = 76.dp)
        }
    }
}

private const val BUCKET_ART = "bucket-list"

/**
 * One thing to do together. The tick pops and lets a few hearts go; what is done stays, crossed out, with who ticked it
 * in [note]. [source] says where it came from. [onDelete] is there only for what I added.
 */
@Composable
fun BucketRow(
    title: String,
    note: String,
    done: Boolean,
    onToggle: () -> Unit,
    toggleLabel: String,
    modifier: Modifier = Modifier,
    source: String? = null,
    deleteLabel: String = "",
    onDelete: (() -> Unit)? = null,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(18.dp)
    val animate = rememberAnimationsEnabled()
    val tick by animateFloatAsState(
        if (done) 1f else 0f,
        tween(if (animate) FloveMotion.SLOW else 0, easing = GameMotion.spring),
        label = "tick",
    )
    var bursts by remember { mutableIntStateOf(0) }
    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (done) c.mint.copy(alpha = 0.07f).over(c.card) else c.card, shape)
                .border(1.dp, if (done) c.mint.copy(alpha = 0.26f) else c.line, shape)
                .padding(start = 4.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .toggleable(done, role = Role.Checkbox) {
                        if (it) bursts++
                        onToggle()
                    }.semantics { contentDescription = toggleLabel },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(28.dp).border(2.dp, if (done) c.mint else c.line2, CircleShape))
                Box(
                    Modifier
                        .size(28.dp)
                        .graphicsLayer {
                            scaleX = tick
                            scaleY = tick
                            alpha = tick.coerceIn(0f, 1f)
                        }.background(c.mint, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(FloveIcons.Check, null, Modifier.size(16.dp), tint = GameColors.ink) }
            }
            Column(
                Modifier.weight(1f).padding(start = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    title,
                    style =
                        FloveTheme.type.label.copy(
                            textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                        ),
                    color = if (done) c.text3 else c.text,
                )
                Text(note, style = FloveTheme.type.caption, color = c.text3)
                if (source != null) SmallPill(source, Modifier.padding(top = 2.dp))
            }
            if (onDelete != null) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onDelete)
                        .semantics { contentDescription = deleteLabel },
                    contentAlignment = Alignment.Center,
                ) { Icon(FloveIcons.X, null, Modifier.size(16.dp), tint = c.text3) }
            }
        }
        ParticleBurst(
            ParticleKind.Hearts,
            bursts,
            Modifier.matchParentSize(),
            origin = Offset(0.08f, 0.5f),
        )
    }
}
