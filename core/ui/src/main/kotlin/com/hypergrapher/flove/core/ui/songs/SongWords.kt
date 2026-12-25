package com.hypergrapher.flove.core.ui.songs

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.SongArt
import com.hypergrapher.flove.core.model.music.NamedSong
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.Track
import com.hypergrapher.flove.core.ui.R

private const val WIDE = 1.2f

/** The song's picture; a cover that is wider than high comes with bars above and below. */
fun songArt(
    ref: SongRef,
    track: Track?,
): SongArt {
    val width = track?.coverWidth
    val height = track?.coverHeight
    val wide =
        if (width != null && height != null && height > 0) {
            width.toFloat() / height > WIDE
        } else {
            ref.service == SongService.YouTube
        }
    return SongArt(ref.seed, track?.coverUrl, barred = wide)
}

val NamedSong.art: SongArt
    get() =
        songArt(ref, track).let { art ->
            // a hum that was taken back keeps a quiet picture of its own
            if (ref.service == SongService.Hum) art.copy(sound = (this as? Song)?.hum?.peaks ?: QuietHum) else art
        }

private val QuietHum = listOf(10, 24, 16, 30, 18, 24, 10)

@Composable
fun SongService.label(): String =
    stringResource(
        when (this) {
            SongService.Spotify -> R.string.song_service_spotify
            SongService.YouTube -> R.string.song_service_youtube
            SongService.Hum -> R.string.song_service_hum
        },
    )

/** "A song from Spotify": what a song is called until somebody gives it a name. */
@Composable
fun SongService.unnamed(): String = stringResource(R.string.song_unnamed, label())

@Composable
fun NamedSong.titleText(): String = title ?: ref.service.unnamed()

@Composable
fun SongReaction.label(): String =
    stringResource(
        when (this) {
            SongReaction.Love -> R.string.song_reaction_love
            SongReaction.Feels -> R.string.song_reaction_feels
            SongReaction.Fire -> R.string.song_reaction_fire
        },
    )

val SongReaction.icon: ImageVector
    get() =
        when (this) {
            SongReaction.Love -> FloveIcons.Heart
            SongReaction.Feels -> FloveIcons.Sparkles
            SongReaction.Fire -> FloveIcons.Flame
        }
