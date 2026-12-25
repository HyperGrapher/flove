package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hypergrapher.flove.core.designsystem.FloatingHearts
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.LiveWaveform
import com.hypergrapher.flove.core.designsystem.RecordButton
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SongArt
import com.hypergrapher.flove.core.designsystem.SongCover
import com.hypergrapher.flove.core.designsystem.Waveform

private val Peaks = listOf(18, 46, 52, 30, 14, 48, 66, 58, 20, 74, 100, 92, 44, 62, 26, 34, 58, 88, 60, 44, 28, 38)
private const val HEARD = 0.42f
private const val FILLED = 0.6f

/** The parts of Hum it (M21D). */
@Composable
internal fun HumGallery() {
    val spacing = FloveTheme.spacing
    var recording by remember { mutableStateOf(true) }
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.s5),
    ) {
        Box(contentAlignment = Alignment.Center) {
            SceneArt(Scene.Hum, size = FloveTheme.sizes.songScene)
            FloatingHearts(Modifier.matchParentSize())
        }
        Waveform(Peaks, progress = { HEARD })
        LiveWaveform(Peaks, FILLED)
        RecordButton(recording, "Record", { recording = !recording }, level = Peaks.first(), filled = FILLED)
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s3)) {
            SongCover(SongArt(seed = 0, sound = Peaks), size = FloveTheme.sizes.sceneSmall)
            SongCover(SongArt(seed = 0, sound = Peaks.reversed()), size = FloveTheme.sizes.sceneSmall)
        }
    }
}
