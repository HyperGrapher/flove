package com.hypergrapher.flove.core.ui.songs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.SongCover
import com.hypergrapher.flove.core.designsystem.SongRow
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.ChosenSong
import com.hypergrapher.flove.core.model.music.NamedSong
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.playable
import com.hypergrapher.flove.core.ui.R

/** Our songs by id, for the memories, letters and dates that name one. The app provides it above all tabs. */
@Immutable
data class SongBook(
    /** Also my own songs that wait in a closed letter. */
    val songs: Map<String, Song> = emptyMap(),
    val ourSongId: String? = null,
    /** A page with a song opened or closed ("Play songs with memories and letters"). */
    val onMoment: (PlayableSong) -> Unit = {},
    val onMomentOver: (PlayableSong) -> Unit = {},
) {
    val ourSong: Song? get() = song(ourSongId)

    fun song(id: String?): Song? = id?.let(songs::get)
}

val LocalSongBook = compositionLocalOf { SongBook() }

/** The one way to choose a song (docs/design/14-music.md 5.5). The app provides it; its pages lie over everything. */
@Stable
interface SongPicker {
    /** This server can search Spotify. */
    val canSearch: Boolean

    /** The current song, the search, Our songs or a link. Shown for as long as it is composed. */
    @Composable
    fun Attach(
        onPick: (ChosenSong) -> Unit,
        onDismiss: () -> Unit,
    )

    /** The search alone. */
    @Composable
    fun Find(
        onPick: (ChosenSong) -> Unit,
        onDismiss: () -> Unit,
    )
}

private object NoSongPicker : SongPicker {
    override val canSearch = false

    @Composable
    override fun Attach(
        onPick: (ChosenSong) -> Unit,
        onDismiss: () -> Unit,
    ) = Unit

    @Composable
    override fun Find(
        onPick: (ChosenSong) -> Unit,
        onDismiss: () -> Unit,
    ) = Unit
}

val LocalSongPicker = staticCompositionLocalOf<SongPicker> { NoSongPicker }

/** The picker for as long as [open]; it closes with a song or without one. */
@Composable
fun PickSong(
    open: Boolean,
    onPick: (ChosenSong) -> Unit,
    onClose: () -> Unit,
) {
    if (!open) return
    LocalSongPicker.current.Attach(
        onPick = {
            onPick(it)
            onClose()
        },
        onDismiss = onClose,
    )
}

/** The song of a memory, a letter or a day: its cover, its name and Play, in the light of [accent]. */
@Composable
fun MomentSongCard(
    heading: String,
    song: Song,
    modifier: Modifier = Modifier,
    accent: Color = ActivityType.Music.color,
    onClick: (() -> Unit)? = null,
) = FloveCard(modifier, accent = accent, edge = true, onClick = onClick) {
    Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        Text(heading, style = FloveTheme.type.eyebrow, color = accent)
        MomentSongRow(song, song.ref.service.label())
    }
}

/** The same without its own card. */
@Composable
fun MomentSongRow(
    song: Song,
    line: String,
    modifier: Modifier = Modifier,
) {
    val playing = LocalSongPlayer.current.playback.isPlaying(song)
    SongRow(
        song.art,
        song.titleText(),
        modifier,
        artist = song.artist,
        source = if (playing) stringResource(R.string.song_playing_now) else line,
        bare = true,
        end = { PlaySongButton(song.playable()) },
    )
}

/** With the switch on, the song starts with the page and pauses when the page is left. */
@Composable
fun SongWithMoment(song: Song?) {
    val book = LocalSongBook.current
    if (song == null) return
    DisposableEffect(song.id) {
        val playable = song.playable()
        book.onMoment(playable)
        onDispose { book.onMomentOver(playable) }
    }
}

/** The row "Song" of an editor: what is chosen with its cover, or the invitation to choose. */
@Composable
fun SongChoiceRow(
    song: NamedSong?,
    onChoose: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) = ListRow(
    title = song?.titleText() ?: stringResource(R.string.song_add),
    subtitle = song?.let { listOfNotNull(it.artist, stringResource(R.string.song_word)).joinToString(" · ") },
    icon = FloveIcons.Music,
    tint = ActivityType.Music.color,
    divider = false,
    onClick = onChoose,
    modifier = modifier,
    trailing =
        song?.let {
            {
                SongCover(it.art, size = FloveTheme.spacing.s10)
                FloveIconButton(FloveIcons.X, stringResource(R.string.song_take_off), onRemove)
            }
        },
)

/** "Our song: Second Sunday". While it plays, its bars move. */
@Composable
fun OurSongPill(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = FlovePill(
    stringResource(R.string.song_ours_named, song.titleText()),
    modifier,
    tone = FlovePillTone.Mint,
    icon = FloveIcons.Music,
    onClick = onClick,
)
