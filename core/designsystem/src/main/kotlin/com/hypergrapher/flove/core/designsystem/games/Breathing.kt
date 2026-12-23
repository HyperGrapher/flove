package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.glowSurface
import com.hypergrapher.flove.core.designsystem.onVisible
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.rememberLoop
import com.hypergrapher.flove.core.designsystem.style
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The repair guide: slow down first, then one calm step after the other (mockup `m16-repair.html`).

/**
 * A flower of light that opens for four seconds and closes for four (mockup `.breath`). It shows how to breathe; with
 * "remove animations" it stands open and says [still] instead.
 */
@Composable
fun BreathingCircle(
    inLabel: String,
    outLabel: String,
    still: String,
    modifier: Modifier = Modifier,
    size: Dp = 210.dp,
    phase: Float? = null,
) {
    val c = FloveTheme.colors
    val animate = rememberAnimationsEnabled()
    var visible by remember { mutableStateOf(false) }
    val loop = rememberLoop(GameMotion.BREATH, visible && animate && phase == null, rest = 0f)
    val moving = animate || phase != null
    val breathingIn by remember { derivedStateOf { (phase ?: loop.floatValue) < 0.5f } }
    Box(
        modifier
            .size(size)
            .onVisible { visible = it }
            .clearAndSetSemantics { contentDescription = still }
            .drawBehind {
                val p = phase ?: if (moving) loop.floatValue else 0.5f
                val open = (0.5 - 0.5 * cos(2 * PI * p)).toFloat()
                val reach = this.size.minDimension * (0.10f + 0.15f * open)
                val petal = this.size.minDimension * (0.15f + 0.08f * open)
                drawCircle(
                    Brush.radialGradient(
                        listOf(c.indigo.copy(alpha = 0.28f + 0.2f * open), c.indigo.copy(alpha = 0f)),
                        center,
                        this.size.minDimension / 2,
                    ),
                )
                rotate(50f * open) {
                    repeat(PETALS) { i ->
                        val angle = 2 * PI * i / PETALS
                        val at = center + Offset((cos(angle) * reach).toFloat(), (sin(angle) * reach).toFloat())
                        val color = if (i % 2 == 0) c.indigo else c.violet2
                        drawCircle(color.copy(alpha = 0.24f), petal, at)
                        drawCircle(c.indigoText.copy(alpha = 0.30f), petal, at, style = Stroke(1.dp.toPx()))
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(breathingIn, animationSpec = tween(BREATH_WORD), label = "breath") { opens ->
            Text(
                when {
                    !moving -> still
                    opens -> inLabel
                    else -> outLabel
                },
                Modifier.widthIn(max = size * 0.55f),
                style = FloveTheme.type.label,
                color = c.text,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private const val PETALS = 6
private const val BREATH_WORD = 600

/** One step of the guide, with words to actually say at its end (mockup `.pg`). */
@Composable
fun GuideStep(
    eyebrow: String,
    icon: ImageVector,
    title: String,
    text: String,
    wordsLabel: String,
    words: String,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .glowSurface(
                RoundedCornerShape(FloveTheme.radii.panel),
                c.card,
                c.indigo.copy(alpha = 0.4f),
                Glow(c.indigo.copy(alpha = 0.28f), 0.1f, 0f, 1.2f, 0.8f),
            ).padding(FloveTheme.spacing.s5),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(icon, c.indigo)
            Text(eyebrow.uppercase(), style = FloveTheme.type.eyebrow, color = c.indigoText)
        }
        Text(title, Modifier.semantics { heading() }, style = FloveTheme.type.prompt, color = c.text)
        Text(text, style = FloveTheme.type.body, color = c.text2)
        Spacer(Modifier.weight(1f, fill = false))
        Column(
            Modifier
                .fillMaxWidth()
                .background(c.indigo.copy(alpha = 0.14f), RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp))
                .border(1.dp, c.indigo.copy(alpha = 0.3f), RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(wordsLabel, style = FloveTheme.type.caption, color = c.indigoText)
            Text(words, style = FloveTheme.type.label, color = c.text)
        }
    }
}
