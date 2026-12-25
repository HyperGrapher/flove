package com.hypergrapher.flove.core.ui.songs

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.MiniPlayer
import com.hypergrapher.flove.core.designsystem.MiniPlayerLabels
import com.hypergrapher.flove.core.designsystem.PlayButton
import com.hypergrapher.flove.core.model.music.Listening
import com.hypergrapher.flove.core.model.music.NamedSong
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.Playback
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyPlayer
import com.hypergrapher.flove.core.ui.R
import java.time.Instant

/** What the buttons of a player do. */
@Immutable
data class SongPlayerActions(
    val onPlay: (PlayableSong) -> Unit = {},
    val onPlayAll: (List<PlayableSong>) -> Unit = {},
    /** "Listen too": the song from where it is for my partner right now. */
    val onJoin: (Listening) -> Unit = {},
    val onToggle: () -> Unit = {},
    val onSeek: (Long) -> Unit = {},
    val onNext: () -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onCloseBar: () -> Unit = {},
    /** The sheet "Connect Spotify"; with something else to do there when the person would rather not. */
    val onOfferConnect: (instead: (() -> Unit)?) -> Unit = {},
    /** The switch in Settings. */
    val onSwitch: (Boolean) -> Unit = {},
)

/** Spotify as every screen sees it (docs/design/14-music.md 5.6). The app provides it above all tabs. */
@Immutable
data class SongPlayer(
    val playback: Playback = Playback(),
    /** The song that is being started. */
    val starting: SongRef? = null,
    val connecting: Boolean = false,
    val actions: SongPlayerActions = SongPlayerActions(),
    val now: () -> Instant = Instant::now,
)

val LocalSongPlayer = compositionLocalOf { SongPlayer() }

/** Where the song is, moving with every frame while it plays. Read it while drawing, not while composing. */
@Composable
fun rememberSongPosition(
    player: SpotifyPlayer?,
    now: () -> Instant,
): LongState {
    val position = remember(player) { mutableLongStateOf(player?.positionAt(now()) ?: 0) }
    if (player?.playing == true) {
        LaunchedEffect(player) {
            while (true) withInfiniteAnimationFrameMillis { position.longValue = player.positionAt(now()) }
        }
    }
    return position
}

fun SpotifyPlayer.share(positionMs: Long): Float = if (lengthMs > 0) positionMs / lengthMs.toFloat() else 0f

/** Spotify can start this song from here, now or once it is connected: it is Spotify's, or may well have it. */
fun Playback.canStart(song: NamedSong): Boolean {
    if (song.ref.service == SongService.Hum) return false
    val may = song.ref.service == SongService.Spotify || song.track?.spotify != null || song.track?.matchedAt == null
    return may && (way == PlayWay.Here || way == PlayWay.Connect)
}

/** The round button beside a song: plays and pauses it in Spotify, or opens it where Flove can't (5.8). */
@Composable
fun PlaySongButton(
    song: PlayableSong,
    modifier: Modifier = Modifier,
) {
    val player = LocalSongPlayer.current
    val playback = player.playback
    if (!playback.canStart(song)) {
        OpenSongButton(song.ref, modifier)
        return
    }
    val playing = playback.isPlaying(song)
    PlayButton(
        playing = playing,
        contentDescription = stringResource(if (playing) R.string.player_pause else R.string.player_play),
        onClick = { if (playback.isOn(song)) player.actions.onToggle() else player.actions.onPlay(song) },
        modifier = modifier,
        loading = player.starting == song.ref,
    )
}

/** The bar with what Flove started, while Spotify plays it. [onOpen] gets the song's id in Our songs, if it has one. */
@Composable
fun SongMiniPlayer(
    onOpen: (songId: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = LocalSongPlayer.current
    val song = state.playback.song ?: return
    val player = state.playback.player ?: return
    val position = rememberSongPosition(player, state.now)
    val next = state.playback.next
    MiniPlayer(
        art = song.art,
        title = song.titleText(),
        line = if (next != null) stringResource(R.string.player_next_is, next.titleText()) else song.artist,
        playing = player.playing,
        fraction = { player.share(position.longValue) },
        labels =
            MiniPlayerLabels(
                open = stringResource(R.string.player_open),
                toggle = stringResource(if (player.playing) R.string.player_pause else R.string.player_play),
                close = stringResource(R.string.player_close),
            ),
        onOpen = { onOpen(song.songId) },
        onToggle = state.actions.onToggle,
        onClose = state.actions.onCloseBar,
        modifier = modifier,
    )
}
