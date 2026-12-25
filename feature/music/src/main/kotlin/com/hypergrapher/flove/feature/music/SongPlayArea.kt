package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.PlayButton
import com.hypergrapher.flove.core.designsystem.SeekBar
import com.hypergrapher.flove.core.designsystem.SoundBars
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyPlayer
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.SongPlayer
import com.hypergrapher.flove.core.ui.songs.canStart
import com.hypergrapher.flove.core.ui.songs.label
import com.hypergrapher.flove.core.ui.songs.rememberSongPosition
import com.hypergrapher.flove.core.ui.songs.share
import com.hypergrapher.flove.core.ui.songs.timeText
import com.hypergrapher.flove.core.ui.R as UiR

/** Asks my partner to hear this with me; while we listen, it plays for both (docs/design/14-music.md 8). */
@Composable
internal fun TogetherButton(
    song: PlayableSong,
    modifier: Modifier = Modifier,
) {
    val listen = LocalListen.current
    val player = LocalSongPlayer.current
    // Spotify has to know the song, or may well
    if (song.spotifyRef == null && song.track?.matchedAt != null) return
    val joined = listen.ui.session?.joined == true
    FloveButton(
        stringResource(if (joined) R.string.listen_for_both else R.string.listen_title),
        {
            // it goes on where I am, so nobody has to start over
            val at =
                player.playback.player
                    ?.takeIf { player.playback.isPlaying(song) }
                    ?.positionAt(player.now())
            listen.onInvite(song, at ?: 0, false)
        },
        modifier,
        variant = FloveButtonVariant.Tonal,
        leadingIcon = FloveIcons.Headphones,
        loading = listen.ui.busy,
    )
}

/** Under the title on a song's page: the player, "Play", or the way to the song's own app (mockups `play…`). */
@Composable
internal fun SongPlayArea(
    song: PlayableSong,
    installed: Boolean,
    onOpen: () -> Unit,
) {
    val state = LocalSongPlayer.current
    val player = state.playback.player
    val spacing = FloveTheme.spacing
    when {
        player != null && state.playback.isOn(song) -> {
            Player(state, player)
        }

        state.playback.canStart(song) -> {
            FloveButton(
                stringResource(UiR.string.player_play),
                { state.actions.onPlay(song) },
                Modifier.fillMaxWidth().padding(top = spacing.s5),
                size = FloveButtonSize.Large,
                leadingIcon = FloveIcons.Play,
                loading = state.starting == song.ref,
            )
            FloveButton(
                stringResource(R.string.song_open_app, song.ref.service.label()),
                onOpen,
                variant = FloveButtonVariant.Ghost,
                size = FloveButtonSize.Small,
            )
        }

        else -> {
            FloveButton(
                stringResource(
                    when {
                        !installed -> R.string.song_open_browser
                        song.ref.service == SongService.Spotify -> R.string.play_in_spotify
                        else -> R.string.play_in_youtube
                    },
                ),
                onOpen,
                Modifier.fillMaxWidth().padding(top = spacing.s5),
                size = FloveButtonSize.Large,
                leadingIcon = FloveIcons.ExternalLink,
            )
        }
    }
}

@Composable
private fun Player(
    state: SongPlayer,
    player: SpotifyPlayer,
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    val position = rememberSongPosition(player, state.now)
    // under the finger the times follow it; the song jumps when it is let go
    var held by remember { mutableStateOf<Float?>(null) }
    val shown by remember(player) {
        derivedStateOf { timeText(held?.let { (it * player.lengthMs).toLong() } ?: position.longValue) }
    }
    val length = timeText(player.lengthMs)
    Column(
        Modifier.fillMaxWidth().padding(top = spacing.s3),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SeekBar(
            fraction = { player.share(position.longValue) },
            spoken = stringResource(R.string.player_place, shown, length),
            onSeek =
                if (player.canSeek) {
                    { state.actions.onSeek((it * player.lengthMs).toLong()) }
                } else {
                    null
                },
            onHold = { held = it },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(shown, style = FloveTheme.type.caption, color = c.text2)
            Text(length, style = FloveTheme.type.caption, color = c.text2)
        }
        Row(
            Modifier.padding(top = spacing.s3),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.s6),
        ) {
            FloveIconButton(
                FloveIcons.SkipBack,
                stringResource(R.string.player_previous),
                state.actions.onPrevious,
                enabled = player.canSkipPrevious,
                tint = if (player.canSkipPrevious) c.text else c.text3,
            )
            PlayButton(
                playing = player.playing,
                contentDescription =
                    stringResource(if (player.playing) UiR.string.player_pause else UiR.string.player_play),
                onClick = state.actions.onToggle,
                big = true,
            )
            FloveIconButton(
                FloveIcons.SkipForward,
                stringResource(R.string.player_next),
                state.actions.onNext,
                enabled = player.canSkipNext,
                tint = if (player.canSkipNext) c.text else c.text3,
            )
        }
        Row(
            Modifier.padding(top = spacing.s4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.s2),
        ) {
            SoundBars(animate = player.playing)
            Text(
                stringResource(if (player.playing) R.string.player_playing_in else R.string.player_paused_in),
                style = FloveTheme.type.caption,
                color = c.text2,
                textAlign = TextAlign.Center,
            )
        }
    }
}
