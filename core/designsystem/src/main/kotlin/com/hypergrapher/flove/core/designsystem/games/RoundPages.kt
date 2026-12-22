package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.glowSurface
import com.hypergrapher.flove.core.designsystem.mix
import com.hypergrapher.flove.core.designsystem.over
import com.hypergrapher.flove.core.model.games.GameType

// What a round ends with: the shared result and the sections under it.

private const val CONFETTI_DELAY = 900L

/**
 * The top of a result (mockup `.rhero`): the type's light, the shared line, and [content] (the ring or the mark).
 * Confetti falls over it once the ring has filled, each time [celebrate] grows.
 */
@Composable
fun ResultHero(
    type: GameType,
    eyebrow: String,
    title: String,
    line: String?,
    celebrate: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val c = FloveTheme.colors
    Box(modifier.fillMaxWidth()) {
        ArtBackground(
            "type-" + type.key.replace('_', '-'),
            type.color,
            Modifier.matchParentSize().drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0.5f to c.bg.copy(alpha = 0f), 1f to c.bg))
            },
        )
        Column(
            Modifier.fillMaxWidth().padding(top = 56.dp, start = 20.dp, end = 20.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                eyebrow.uppercase(),
                style = FloveTheme.type.eyebrow,
                color = type.color.mix(0.75f, Color.White),
                textAlign = TextAlign.Center,
            )
            Text(
                title,
                Modifier.padding(top = 8.dp).semantics { heading() },
                style = FloveTheme.type.gameTitle,
                color = c.text,
                textAlign = TextAlign.Center,
            )
            if (line != null) {
                Text(
                    line,
                    Modifier.padding(top = 6.dp).widthIn(max = 300.dp),
                    style = FloveTheme.type.body,
                    color = c.text2,
                    textAlign = TextAlign.Center,
                )
            }
            Box(Modifier.padding(top = 18.dp)) { content() }
        }
        ParticleBurst(
            ParticleKind.Confetti,
            celebrate,
            Modifier.matchParentSize(),
            origin = Offset(0.5f, 0.35f),
            startDelayMillis = CONFETTI_DELAY,
        )
    }
}

/** The title of a section under a result, with its icon and how many there are (mockup `.rsec h3`). */
@Composable
fun ResultHeading(
    icon: ImageVector,
    title: String,
    tint: Color,
    modifier: Modifier = Modifier,
    note: String? = null,
    count: Int? = null,
) {
    val c = FloveTheme.colors
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(36.dp).background(tint.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(18.dp), tint = tint) }
        Column(Modifier.weight(1f)) {
            Text(title, Modifier.semantics { heading() }, style = FloveTheme.type.section, color = c.text)
            if (note != null) Text(note, style = FloveTheme.type.caption, color = c.text2)
        }
        if (count != null) {
            Text(
                count.toString(),
                Modifier.background(tint.copy(alpha = 0.14f), CircleShape).padding(horizontal = 10.dp, vertical = 3.dp),
                style = FloveTheme.type.pill,
                color = tint,
            )
        }
    }
}

/** One prompt worth taking off the phone (mockup `.callcard`): quoted, with a way into the calendar. */
@Composable
fun QuoteCard(
    quote: String,
    note: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector = FloveIcons.PhoneCall,
    action: @Composable ColumnScope.() -> Unit,
) {
    val c = FloveTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .glowSurface(
                RoundedCornerShape(FloveTheme.radii.xl),
                c.card,
                color.copy(alpha = 0.4f),
                Glow(color.copy(alpha = 0.24f), 1f, 0f, 1.1f, 0.9f),
            ).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = color)
        Text(quote, style = FloveTheme.type.cardTitle, color = c.text)
        Text(note, style = FloveTheme.type.small, color = c.text2)
        action()
    }
}

/** A Deep Talk exchange: its rung, the question, and what both wrote as bubbles (mockup `.xcard`). */
@Composable
fun ExchangeCard(
    rung: String,
    area: String,
    question: String,
    depth: Int,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = FloveTheme.colors
    val strength = 0.06f + 0.06f * depth
    Column(
        modifier
            .fillMaxWidth()
            .glowSurface(
                RoundedCornerShape(FloveTheme.radii.xl),
                c.card,
                c.rose.copy(alpha = 0.12f * depth + 0.08f),
                Glow(c.rose.copy(alpha = strength), 0f, 0f, 1.1f, 0.7f),
            ).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                rung,
                Modifier.background(c.roseSoft, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
                style = FloveTheme.type.mood,
                color = c.roseText,
            )
            Text(area, style = FloveTheme.type.caption, color = c.text2)
        }
        Text(question, Modifier.semantics { heading() }, style = FloveTheme.type.cardName, color = c.text)
        content()
    }
}
