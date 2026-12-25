package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hypergrapher.flove.core.designsystem.ClipBar
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.MysteryRecord
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.games.CoupleFaces
import com.hypergrapher.flove.core.designsystem.games.FacePicker
import com.hypergrapher.flove.core.designsystem.games.FaceResult
import com.hypergrapher.flove.core.designsystem.games.WHO_PARTNER
import com.hypergrapher.flove.core.model.ActivityType

private const val HEARD = 0.4f
private const val START = 0.34f
private const val WINDOW = 0.05f

/** The parts of Guess the song and Who sent it? (M21E). A tap on the record starts and stops it. */
@Composable
internal fun GuessSongGallery() {
    val spacing = FloveTheme.spacing
    val faces = CoupleFaces("A", "D")
    var playing by remember { mutableStateOf(true) }
    var start by remember { mutableFloatStateOf(START) }
    var who by remember { mutableStateOf(WHO_PARTNER) }
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.s5),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s4)) {
            SceneArt(Scene.Record, size = FloveTheme.sizes.sceneHero)
            SceneArt(Scene.WhoSent, size = FloveTheme.sizes.sceneHero)
        }
        MysteryRecord(playing, { HEARD }, Modifier.clickable { playing = !playing })
        MysteryRecord(false, { 0f }, size = FloveTheme.sizes.sceneEmpty)
        ClipBar(start, WINDOW, { start = it.coerceIn(0f, 1 - WINDOW) }, "Start", "1:12", heard = { HEARD })
        FacePicker(faces, "You", "Deniz", who, { who = it }, ActivityType.Music.color)
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s3)) {
            FaceResult(faces, mine = true, right = true, spoken = "You were right")
            FaceResult(faces, mine = false, right = false, spoken = "Deniz was not")
        }
    }
}
