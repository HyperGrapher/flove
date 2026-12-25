package com.hypergrapher.flove.feature.feed

import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.SongRow
import com.hypergrapher.flove.core.model.feed.FeedItem
import com.hypergrapher.flove.core.model.feed.FeedTypes
import com.hypergrapher.flove.core.model.feed.NeedsYouRules
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.titleText

/** The answer a "reacted to your song" row is about; its icon stands on the rail. */
internal val FeedItem.reactionToSong: SongReaction?
    get() =
        if (event.type == FeedTypes.SONG_REACTED) {
            SongReaction.of(NeedsYouRules.payloadField(event, "reaction"))
        } else {
            null
        }

/** The song a row is about: the payload never names it, so it comes from the phone. */
@Composable
internal fun SongPreview(song: Song?) {
    if (song == null) return
    SongRow(
        song.art,
        song.titleText(),
        Modifier.padding(top = FloveTheme.spacing.s1, end = FloveTheme.spacing.s5),
        artist = song.artist,
        bare = true,
        coverSize = FloveTheme.sizes.songCoverRow,
    )
}

internal fun songText(
    context: Context,
    mine: Boolean,
    name: String,
    item: FeedItem,
): String =
    if (item.event.type == FeedTypes.OUR_SONG_SET) {
        context.getString(if (mine) R.string.feed_our_song_mine else R.string.feed_our_song, name)
    } else if (item.event.type == FeedTypes.SONG_REACTED) {
        val text =
            when (item.reactionToSong) {
                SongReaction.Feels -> if (mine) R.string.feed_song_feels_mine else R.string.feed_song_feels
                SongReaction.Fire -> if (mine) R.string.feed_song_fire_mine else R.string.feed_song_fire
                else -> if (mine) R.string.feed_song_love_mine else R.string.feed_song_love
            }
        context.getString(text, name)
    } else {
        val today = NeedsYouRules.payloadField(item.event, "today") == "true"
        when {
            today && mine -> context.getString(R.string.feed_song_today_mine)
            today -> context.getString(R.string.feed_song_today, name)
            mine -> context.getString(R.string.feed_song_shared_mine)
            else -> context.getString(R.string.feed_song_shared, name)
        }
    }
