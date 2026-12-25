package com.hypergrapher.flove.core.ui.songs

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.PlayButton
import com.hypergrapher.flove.core.designsystem.Waveform
import com.hypergrapher.flove.core.ui.R

/** How often the player says where it is; the drawing glides from one word to the next. */
private const val STEP_MS = 60

/** A hum as its button and its drawing see it. */
data class HumSounding(
    val on: Boolean = false,
    val loading: Boolean = false,
    /** 0 to 1. */
    val progress: Float = 0f,
    val failed: Boolean = false,
)

/** What part of the drawing is in colour: all of it at rest, and what was heard while it plays. */
@Composable
fun rememberHeard(sounding: HumSounding): () -> Float {
    val heard = remember { Animatable(1f) }
    val playing = sounding.on && !sounding.loading
    LaunchedEffect(playing, sounding.progress) {
        when {
            !playing -> heard.animateTo(1f)
            sounding.progress < heard.value -> heard.snapTo(sounding.progress)
            else -> heard.animateTo(sounding.progress, tween(STEP_MS, easing = LinearEasing))
        }
    }
    return { heard.value }
}

/** The button of a hum; it stops the hum that sounds. */
@Composable
fun HumButton(
    sounding: HumSounding,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    big: Boolean = false,
) = PlayButton(
    playing = sounding.on && !sounding.loading,
    contentDescription = stringResource(if (sounding.on) R.string.hum_stop else R.string.hum_play),
    onClick = onToggle,
    modifier = modifier,
    big = big,
    loading = sounding.loading,
)

/** Play, the drawing of a recording and its length, in one line (mockup `hum-title`). */
@Composable
fun HumLine(
    peaks: List<Int>,
    durationMs: Int,
    sounding: HumSounding,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) = Row(
    modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4),
) {
    HumButton(sounding, onToggle)
    Waveform(peaks, Modifier.weight(1f), height = 40.dp, bars = 30, progress = rememberHeard(sounding))
    Text(timeText(durationMs.toLong()), style = FloveTheme.type.small, color = FloveTheme.colors.text3)
}
