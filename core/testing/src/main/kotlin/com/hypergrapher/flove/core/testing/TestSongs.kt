package com.hypergrapher.flove.core.testing

import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.Track

private const val SPOTIFY_ID = 22

/** An invented song for the screens outside the music. The last letters of [id] choose its drawn cover. */
fun testSong(
    id: String,
    title: String,
    artist: String,
    by: String = "me",
): Song =
    Song(
        id,
        by,
        SongRef(SongService.Spotify, id.padEnd(SPOTIFY_ID, '0')),
        createdAt = FixedClock.instant,
        track = Track(title, artist, durationMs = 221_000),
    )
