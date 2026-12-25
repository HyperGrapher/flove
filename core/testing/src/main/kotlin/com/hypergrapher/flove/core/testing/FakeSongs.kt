package com.hypergrapher.flove.core.testing

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.CurrentSongSource
import com.hypergrapher.flove.core.data.SpotifyRemote
import com.hypergrapher.flove.core.data.SpotifySignal
import com.hypergrapher.flove.core.model.music.MomentSong
import com.hypergrapher.flove.core.model.music.MomentSource
import com.hypergrapher.flove.core.model.music.ResolvedSong
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongLink
import com.hypergrapher.flove.core.model.music.SongLookup
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongSearch
import com.hypergrapher.flove.core.model.music.SongSearchState
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyLink
import com.hypergrapher.flove.core.model.music.SpotifyPlayer
import com.hypergrapher.flove.core.model.music.SpotifyProblem
import com.hypergrapher.flove.core.model.music.SpotifyVersion
import com.hypergrapher.flove.core.model.music.Track
import com.hypergrapher.flove.core.network.SongDraft
import com.hypergrapher.flove.core.network.SongsDataSource
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.LocalDate

/** The server's part of the songs, in memory. */
@Suppress("TooManyFunctions") // one per server function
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

    /** What this phone said about its Spotify, in order. */
    val abilities = mutableListOf<Boolean?>()

    override suspend fun setMusicAbility(canPlay: Boolean?) {
        failIfSet()
        abilities += canPlay
    }

    /** What the server can do. */
    var parts = setOf("spotify_search", "youtube_search")

    override suspend fun parts(): Set<String> {
        failIfSet()
        return parts
    }

    /** What the search finds, by service; a service that isn't here is off. */
    val catalogue = mutableMapOf<SongService, SongSearch>()
    val searched = mutableListOf<String>()

    override suspend fun search(
        query: String,
        service: SongService,
        offset: Int,
    ): SongSearch {
        failIfSet()
        searched += "${service.key} $query $offset"
        val all = catalogue[service] ?: return SongSearch(SongSearchState.Off)
        val page = all.results.drop(offset).take(SEARCH_PAGE)
        return all.copy(results = page, more = all.more || all.results.size > offset + SEARCH_PAGE)
    }

    /** The Spotify versions, by YouTube id. */
    val versions = mutableMapOf<String, SpotifyVersion>()
    val matched = mutableListOf<String>()

    override suspend fun match(youtubeId: String): SpotifyVersion? {
        failIfSet()
        matched += youtubeId
        val ref = SongRef(SongService.YouTube, youtubeId)
        tracks[ref]?.let { tracks[ref] = it.copy(spotify = versions[youtubeId], matchedAt = now) }
        return versions[youtubeId]
    }

    var ourSong: String? = null

    override suspend fun setOurSong(songId: String?) {
        failIfSet()
        ourSong = songId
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

private const val SEARCH_PAGE = 10

/** The Spotify app of a test: it does what it is told, and a test can press its buttons too. */
class FakeSpotifyRemote(
    override var installed: Boolean = true,
    var canPlay: Boolean = true,
    private val clock: Clock = FixedClock,
) : SpotifyRemote {
    override val link = MutableStateFlow<SpotifyLink>(SpotifyLink.Off)
    override val player = MutableStateFlow<SpotifyPlayer?>(null)

    /** Every connection asked for: true when Spotify may have shown its page. */
    val asked = mutableListOf<Boolean>()
    val queue = mutableListOf<SongRef>()
    val played = mutableListOf<SongRef>()
    var problem: SpotifyProblem? = null
    var works = true

    /** What Spotify calls a song. */
    var names: (SongRef) -> Track = { Track(it.id) }

    override suspend fun connect(ask: Boolean): SpotifyProblem? {
        asked += ask
        problem?.let { return it }
        link.value = SpotifyLink.Connected(canPlay)
        return null
    }

    override fun disconnect() {
        link.value = SpotifyLink.Off
        player.value = null
    }

    /** Spotify goes on to [song], from here or from Spotify itself. */
    fun nowPlaying(
        song: SongRef,
        playing: Boolean = true,
        positionMs: Long = 0,
    ) {
        val track = names(song)
        player.value =
            SpotifyPlayer(
                song,
                track.title,
                track.artist,
                track.durationMs ?: SONG_MS,
                positionMs,
                clock.now(),
                playing,
            )
    }

    override suspend fun play(song: SongRef): Boolean {
        if (works) {
            played += song
            nowPlaying(song)
        }
        return works
    }

    override suspend fun resume() = change { it.copy(playing = true, at = clock.now()) }

    override suspend fun pause() =
        change {
            it.copy(playing = false, positionMs = it.positionAt(clock.now()), at = clock.now())
        }

    override suspend fun seekTo(positionMs: Long) = change { it.copy(positionMs = positionMs, at = clock.now()) }

    override suspend fun next(): Boolean {
        if (works) queue.removeFirstOrNull()?.let(::nowPlaying)
        return works
    }

    override suspend fun previous() = seekTo(0)

    override suspend fun queue(song: SongRef): Boolean {
        if (works) queue += song
        return works
    }

    private fun change(how: (SpotifyPlayer) -> SpotifyPlayer): Boolean {
        if (works) player.value = player.value?.let(how)
        return works
    }

    private companion object {
        const val SONG_MS = 200_000L
    }
}

/** Spotify on this phone, saying what a test wants. */
class FakeCurrentSong(
    initial: SpotifySignal = SpotifySignal(),
) : CurrentSongSource {
    override val signals = MutableStateFlow(initial)
}
