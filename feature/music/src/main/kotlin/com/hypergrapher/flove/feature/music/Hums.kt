package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.data.HumPlayback
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.ui.songs.HumLine
import com.hypergrapher.flove.core.ui.songs.HumSounding

/** What the player says about the hum [id]. */
internal fun HumPlayback.of(id: String) =
    if (this.id == id) HumSounding(isOn(id), loading, progress, failed) else HumSounding()

/** Under the title of a kept hum: the voice itself, or that it was taken back. */
@Composable
internal fun HumPlayArea(
    song: Song,
    humming: HumPlayback,
    onListen: () -> Unit,
) {
    val sound = song.hum
    val sounding = humming.of(song.id)
    Column(
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s5),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        if (sound != null) {
            FloveCard(Modifier.fillMaxWidth(), accent = FloveTheme.colors.rose) {
                HumLine(sound.peaks, sound.durationMs, sounding, onListen)
            }
        }
        val line =
            when {
                sound == null -> R.string.song_hum_gone
                sounding.failed -> R.string.song_hum_failed
                else -> return@Column
            }
        Text(
            stringResource(line),
            style = FloveTheme.type.small,
            color = FloveTheme.colors.text2,
            textAlign = TextAlign.Center,
        )
    }
}
