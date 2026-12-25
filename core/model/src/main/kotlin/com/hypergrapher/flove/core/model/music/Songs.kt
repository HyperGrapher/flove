package com.hypergrapher.flove.core.model.music

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Where a song plays. [key] is the server's name for it. */
@Serializable
enum class SongService(
    val key: String,
    internal val idShape: String,
) {
    Spotify("spotify", "[A-Za-z0-9]{22}"),
    YouTube("youtube", "[A-Za-z0-9_-]{11}"),

    /** One of us hummed it (M21D). Its id is the round's; it plays from Flove and can't be shared as a link. */
    Hum("hum", "[0-9a-f-]{36}"),
    ;

    companion object {
        fun of(key: String): SongService? = entries.firstOrNull { it.key == key }

        /** The services a link can come from. */
        val linked = listOf(Spotify, YouTube)
    }
}

/** One song at one service; everything Flove keeps of a shared link. */
@Serializable
data class SongRef(
    val service: SongService,
    val id: String,
) {
    val valid: Boolean get() = Regex(service.idShape).matches(id)

    /** The song's address, built from the id alone; the app of the service opens it. */
    val url: String
        get() =
            when (service) {
                SongService.Spotify -> "https://open.spotify.com/track/$id"
                SongService.YouTube -> "https://music.youtube.com/watch?v=$id"
                SongService.Hum -> ""
            }

    /** Picks the drawn cover: the same on both phones and after a new install. */
    val seed: Int get() = "${service.key}:$id".fold(0) { hash, char -> hash * HASH_STEP + char.code } and Int.MAX_VALUE

    private companion object {
        const val HASH_STEP = 31
    }
}

/** What the service says about a song. */
data class Track(
    val title: String,
    val artist: String? = null,
    val coverUrl: String? = null,
    val coverWidth: Int? = null,
    val coverHeight: Int? = null,
    val durationMs: Long? = null,
    val fetchedAt: Instant = Instant.EPOCH,
    /** The same song at Spotify, for a song of YouTube Music. */
    val spotify: SpotifyVersion? = null,
    /** When somebody last asked for [spotify]; null when nobody did. */
    val matchedAt: Instant? = null,
)

/** What Spotify calls a song of YouTube Music. Not [sure]: the two of you say whether it is the same. */
data class SpotifyVersion(
    val id: String,
    val sure: Boolean,
    val title: String,
    val artist: String? = null,
    val coverUrl: String? = null,
    val durationMs: Long? = null,
) {
    val ref: SongRef get() = SongRef(SongService.Spotify, id)
}

/** The three answers to a song. */
enum class SongReaction(
    val key: String,
) {
    Love("love"),
    Feels("feels"),
    Fire("fire"),
    ;

    companion object {
        fun of(key: String?): SongReaction? = entries.firstOrNull { it.key == key }
    }
}

/** A song with a name: own words first, then what the service says. Without either, screens say "A song from …". */
interface NamedSong {
    val ref: SongRef
    val ownTitle: String?
    val ownArtist: String?
    val track: Track?

    val title: String? get() = ownTitle ?: track?.title
    val artist: String? get() = ownArtist ?: track?.artist

    /** What Spotify has to be asked for: the song itself, or its version there when that is certain. */
    val spotifyRef: SongRef?
        get() = if (ref.service == SongService.Spotify) ref else track?.spotify?.takeIf { it.sure }?.ref
}

/** A song in "Our songs". */
data class Song(
    val id: String,
    val sharedBy: String,
    override val ref: SongRef,
    override val ownTitle: String? = null,
    override val ownArtist: String? = null,
    val note: String? = null,
    /** The couple day it is somebody's pick of; null for a song that only went to Our songs. */
    val day: LocalDate? = null,
    val createdAt: Instant,
    override val track: Track? = null,
    /** By user id. Only the partner of the sharer can react. */
    val reactions: Map<String, SongReaction> = emptyMap(),
    /** My closed letter it waits in; nobody else knows of it yet. */
    val letterId: String? = null,
    /** The voice of a kept hum; null for every other song and once the hummer took the hum back. */
    val hum: HumSound? = null,
) : NamedSong

/** A person's Song of the moment: one each, replaced as often as they like. */
data class MomentSong(
    val userId: String,
    override val ref: SongRef,
    override val ownTitle: String? = null,
    override val ownArtist: String? = null,
    val note: String? = null,
    val source: MomentSource = MomentSource.Picked,
    val setAt: Instant,
    override val track: Track? = null,
    /** The song is in Our songs under that person's name. */
    val kept: Boolean = false,
) : NamedSong

enum class MomentSource(
    val key: String,
) {
    SpotifyNow("spotify_now"),
    Picked("picked"),
    ;

    companion object {
        fun of(key: String): MomentSource = entries.firstOrNull { it.key == key } ?: Picked
    }
}

/** Where the share sheet sends a song. */
enum class SongPlace { Today, Moment, OnlyOurs }

/** What the server answered about a shared text. [track] is null when the service had no answer. */
data class ResolvedSong(
    val ref: SongRef,
    val track: Track? = null,
    val lookup: SongLookup = SongLookup.Ok,
)

enum class SongLookup { Ok, NotFound, Unavailable }

/** The song that Spotify on this phone plays, or played last. It stays on the phone until I share it. */
data class CurrentSong(
    val ref: SongRef,
    val title: String,
    val artist: String?,
    val playing: Boolean,
    /** On a computer or another phone, as the connected account says (M21F). */
    val elsewhere: Boolean = false,
)

/** A song that a search found. */
data class FoundSong(
    override val ref: SongRef,
    override val track: Track,
) : NamedSong {
    override val ownTitle: String? get() = null
    override val ownArtist: String? get() = null
}

/** What came of a search at one service. */
data class SongSearch(
    val state: SongSearchState,
    val results: List<FoundSong> = emptyList(),
    val more: Boolean = false,
    /** When YouTube Music can be searched again, for [SongSearchState.UsedUp]. */
    val backAt: Instant? = null,
)

enum class SongSearchState {
    Ok,

    /** This build or this day has no key for it: the section isn't there. */
    Off,
    UsedUp,
    Unavailable,
}

/** The song of a memory or a letter as the person chose it. */
@Serializable
sealed interface SongPick {
    /** One of Our songs. */
    @Serializable
    data class Ours(
        val songId: String,
    ) : SongPick

    /** A new one; it goes into Our songs too. */
    @Serializable
    data class New(
        val ref: SongRef,
        val title: String? = null,
        val artist: String? = null,
    ) : SongPick

    /** The song it had comes off. */
    @Serializable
    data object Remove : SongPick
}

/** A song somebody chose in the picker, with what the form shows of it until it is saved. */
@Serializable
data class ChosenSong(
    val pick: SongPick,
    override val ref: SongRef,
    val name: String?,
    val by: String? = null,
    val coverUrl: String? = null,
    val coverWidth: Int? = null,
    val coverHeight: Int? = null,
) : NamedSong {
    override val ownTitle: String? get() = name
    override val ownArtist: String? get() = by
    override val track: Track?
        get() = name?.let { Track(it, by, coverUrl, coverWidth, coverHeight) }
}

/** The song of a memory or a letter while it is being edited. [was] is what it had before. */
@Serializable
data class SongChoice(
    val was: String? = null,
    val chosen: ChosenSong? = null,
    val removed: Boolean = false,
) {
    /** What the server is told; null when nothing changed. */
    val pick: SongPick?
        get() =
            when {
                chosen != null -> chosen.pick
                removed && was != null -> SongPick.Remove
                else -> null
            }

    fun choose(song: ChosenSong) = copy(chosen = song, removed = false)

    fun remove() = copy(chosen = null, removed = true)

    /** The song as the form shows it; [find] looks in Our songs. */
    fun shown(find: (String) -> NamedSong?): NamedSong? = chosen ?: was?.takeIf { !removed }?.let(find)

    fun keep(): String = Json.encodeToString(this)

    companion object {
        /** What [keep] wrote; null for anything else. */
        fun restore(kept: String?): SongChoice? =
            kept?.let { runCatching { Json.decodeFromString<SongChoice>(it) }.getOrNull() }
    }
}

object SongRules {
    const val SEARCH_FROM = 2

    const val TITLE_MAX = 80
    const val NOTE_MAX = 280

    /** A track this old is looked up again when somebody opens the song. */
    val TRACK_AGE: Duration = Duration.ofDays(30)

    fun stale(
        track: Track?,
        now: Instant,
    ): Boolean = track == null || track.fetchedAt.isBefore(now.minus(TRACK_AGE))

    /** A song of YouTube Music whose Spotify version nobody looked for lately. */
    fun unmatched(
        song: NamedSong,
        now: Instant,
    ): Boolean =
        song.ref.service == SongService.YouTube &&
            song.track?.matchedAt?.isAfter(now.minus(TRACK_AGE)) != true

    /** The first pick of the day goes to Home; after that a song goes to the moment, unless somebody says otherwise. */
    fun defaultPlace(pickedToday: Boolean): SongPlace = if (pickedToday) SongPlace.Moment else SongPlace.Today

    /** Who picked what on [day]; at most one each, since the server moves the day to the newer pick. */
    fun pickOf(
        songs: List<Song>,
        person: String,
        day: LocalDate,
    ): Song? = songs.firstOrNull { it.day == day && it.sharedBy == person }

    /** Our songs by month in the reader's zone, newest first. */
    fun byMonth(
        songs: List<Song>,
        zone: ZoneId,
    ): List<Pair<YearMonth, List<Song>>> =
        songs
            .sortedByDescending { it.createdAt }
            .groupBy { YearMonth.from(it.createdAt.atZone(zone)) }
            .toList()
}
