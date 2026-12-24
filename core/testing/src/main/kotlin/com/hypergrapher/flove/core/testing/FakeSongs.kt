package com.hypergrapher.flove.core.testing

import com.hypergrapher.flove.core.data.CurrentSongSource
import com.hypergrapher.flove.core.data.SpotifySignal
import com.hypergrapher.flove.core.model.music.MomentSong
import com.hypergrapher.flove.core.model.music.MomentSource
import com.hypergrapher.flove.core.model.music.ResolvedSong
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongLink
import com.hypergrapher.flove.core.model.music.SongLookup
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.Track
import com.hypergrapher.flove.core.network.SongDraft
import com.hypergrapher.flove.core.network.SongsDataSource
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.LocalDate

/** The server's part of the songs, in memory. */
class FakeSongsDataSource(
    private val me: String = "me",
) : SongsDataSource {
    val songs = mutableListOf<Song>()
    val moments = mutableMapOf<String, MomentSong>()

    /** What the services know; everything else has no name here. */
    val tracks = mutableMapOf<SongRef, Track>()
    var error: Throwable? = null

    /** Fails only the look-up. */
    var resolveError: Throwable? = null
    var today: LocalDate = LocalDate.of(2026, 12, 16)
    var now: Instant = FixedClock.instant
    val resolved = mutableListOf<String>()
    private var counter = 0

    private fun failIfSet() {
        error?.let { throw it }
    }

    override suspend fun list(
        before: Instant?,
        limit: Int,
    ): List<Song> {
        failIfSet()
        return songs
            .filter { before == null || it.createdAt.isBefore(before) }
            .sortedByDescending { it.createdAt }
            .take(limit)
            .map { it.copy(track = tracks[it.ref] ?: it.track) }
    }

    override suspend fun moments(): List<MomentSong> {
        failIfSet()
        return moments.values.map { moment ->
            moment.copy(
                track = tracks[moment.ref] ?: moment.track,
                kept = songs.any { it.ref == moment.ref && it.sharedBy == moment.userId },
            )
        }
    }

    override suspend fun resolve(text: String): ResolvedSong {
        resolved += text
        failIfSet()
        resolveError?.let { throw it }
        val link = checkNotNull(SongLink.read(text) as? SongLink.Found) { "FLOVE:INVALID:link" }
        val track = tracks[link.ref]
        return ResolvedSong(link.ref, track, if (track == null) SongLookup.Unavailable else SongLookup.Ok)
    }

    override suspend fun share(
        song: SongDraft,
        today: Boolean,
    ): String {
        failIfSet()
        needName(song)
        if (today) songs.replaceAll { if (it.sharedBy == me && it.day == this.today) it.copy(day = null) else it }
        val id = "song-${++counter}"
        songs +=
            Song(
                id = id,
                sharedBy = me,
                ref = song.ref,
                ownTitle = song.title,
                ownArtist = song.artist,
                note = song.note,
                day = this.today.takeIf { today },
                createdAt = now.plusSeconds(counter.toLong()),
            )
        return id
    }

    private fun needName(song: SongDraft) {
        check(song.title != null || song.ref in tracks) { "FLOVE:INVALID:title" }
    }

    override suspend fun edit(
        songId: String,
        title: String?,
        artist: String?,
        note: String?,
    ) {
        failIfSet()
        songs.replaceAll { if (it.id == songId) it.copy(ownTitle = title, ownArtist = artist, note = note) else it }
    }

    override suspend fun delete(songId: String) {
        failIfSet()
        songs.removeAll { it.id == songId }
    }

    override suspend fun react(
        songId: String,
        reaction: SongReaction?,
    ) {
        failIfSet()
        songs.replaceAll {
            if (it.id != songId) {
                it
            } else {
                it.copy(reactions = if (reaction == null) it.reactions - me else it.reactions + (me to reaction))
            }
        }
    }

    override suspend fun setMoment(
        song: SongDraft,
        source: MomentSource,
        setAt: Instant?,
    ) {
        failIfSet()
        needName(song)
        moments[me] = MomentSong(me, song.ref, song.title, song.artist, song.note, source, setAt ?: now)
    }

    override suspend fun clearMoment() {
        failIfSet()
        moments.remove(me)
    }

    override suspend fun keepMoment(userId: String) {
        failIfSet()
        val moment = moments.getValue(userId)
        if (songs.any { it.ref == moment.ref && it.sharedBy == userId }) return
        songs +=
            Song(
                id = "song-${++counter}",
                sharedBy = userId,
                ref = moment.ref,
                ownTitle = moment.ownTitle,
                ownArtist = moment.ownArtist,
                note = moment.note,
                createdAt = now.plusSeconds(counter.toLong()),
            )
    }
}

/** Spotify on this phone, saying what a test wants. */
class FakeCurrentSong(
    initial: SpotifySignal = SpotifySignal(),
) : CurrentSongSource {
    override val signals = MutableStateFlow(initial)
}
