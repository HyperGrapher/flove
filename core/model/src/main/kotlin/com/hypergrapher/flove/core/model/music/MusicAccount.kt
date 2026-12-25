package com.hypergrapher.flove.core.model.music

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** What the connected Spotify account is used for, each with its own [scopes] (docs/design/14-music.md 7). */
enum class SpotifyPart(
    val scopes: List<String>,
) {
    /** My partner sees what I am listening to. */
    Now(listOf("user-read-currently-playing")),

    /** My last plays in the picker. */
    Recent(listOf("user-read-recently-played")),

    /** Songs we both play. */
    Taste(listOf("user-top-read")),

    /** Our songs as a playlist. Reading is only for noticing that it was deleted in Spotify. */
    Playlist(listOf("playlist-modify-private", "playlist-read-private")),
}

/** My switches, and what my partner's mean for me. */
data class MusicAccount(
    val connected: Boolean = false,
    /** Spotify still takes Flove's word. */
    val works: Boolean = false,
    /** The yes in Spotify ran out, or will within days. */
    val again: Boolean = false,
    val scopes: Set<String> = emptySet(),
    val showNow: Boolean = false,
    val showRecent: Boolean = false,
    val shareTaste: Boolean = false,
    val playlist: OurPlaylist? = null,
    val partnerShowsNow: Boolean = false,
    val partnerSharesTaste: Boolean = false,
) {
    fun may(part: SpotifyPart): Boolean = works && scopes.containsAll(part.scopes)

    fun isOn(part: SpotifyPart): Boolean =
        when (part) {
            SpotifyPart.Now -> showNow
            SpotifyPart.Recent -> showRecent
            SpotifyPart.Taste -> shareTaste
            SpotifyPart.Playlist -> playlist != null
        }
}

/** Our songs in my own Spotify. */
data class OurPlaylist(
    val id: String,
    val songs: Int,
    /** Songs of YouTube Music without a certain version in Spotify. */
    val leftOut: Int = 0,
    /** Something changed that isn't there yet. */
    val waits: Boolean = false,
) {
    val url: String get() = "https://open.spotify.com/playlist/$id"
}

/** Why Spotify gave no answer in somebody's name. */
enum class AccountProblem {
    /** The person said no in the browser. */
    SaidNo,

    /** This account isn't in the list of Flove's app at Spotify. */
    NotListed,

    /** Only signing in again helps. */
    Again,
    Offline,
    Failed,
}

/** What somebody listens to in Spotify, as it was [at] a moment. */
data class Listening(
    val song: FoundSong,
    val playing: Boolean,
    val positionMs: Long,
    val at: Instant,
) {
    private val lengthMs: Long get() = song.track.durationMs ?: LENGTH_GUESS_MS

    fun positionAt(now: Instant): Long {
        val gone = if (playing) Duration.between(at, now).toMillis().coerceAtLeast(0) else 0
        return (positionMs + gone).coerceAtMost(lengthMs)
    }

    /**
     * It is still worth showing: it plays, and by its length it isn't long over. The grace is one look at Spotify, so
     * the line doesn't blink between two songs.
     */
    fun shows(now: Instant): Boolean =
        playing && Duration.between(at, now).toMillis() < lengthMs - positionMs + GRACE_MS

    private companion object {
        const val LENGTH_GUESS_MS = 240_000L
        const val GRACE_MS = 40_000L
    }
}

/** A song of my last plays with every time I played it, newest first. */
data class RecentSong(
    val song: FoundSong,
    val times: List<Instant>,
) {
    fun plays(
        now: Instant,
        zone: ZoneId,
    ): Plays {
        val today = now.atZone(zone).toLocalDate()
        val days = times.map { it.atZone(zone).toLocalDate() }
        val week = days.count { ChronoUnit.DAYS.between(it, today) < WEEK }
        val last = days.maxOrNull() ?: today
        return when {
            week > 1 && days.count { it == today } == week -> Plays.Today(week)
            week > 1 -> Plays.Week(week)
            else -> Plays.Once(last)
        }
    }

    private companion object {
        const val WEEK = 7
    }
}

/** How often, in the words of the picker: "Twice today", "4 times this week", "Yesterday". */
sealed interface Plays {
    data class Today(
        val count: Int,
    ) : Plays

    data class Week(
        val count: Int,
    ) : Plays

    data class Once(
        val day: LocalDate,
    ) : Plays
}

/** What is on both people's lists, and what only my partner plays. */
data class CommonSongs(
    val both: List<CommonSong> = emptyList(),
    val tips: List<FoundSong> = emptyList(),
) {
    val empty: Boolean get() = both.isEmpty() && tips.isEmpty()
}

data class CommonSong(
    val song: FoundSong,
    val span: CommonSpan,
)

/** Since when both of us play it. */
enum class CommonSpan(
    val key: String,
) {
    Year("year"),
    HalfYear("half"),
    Month("month"),

    /** Each of us, but not at the same time. */
    Apart("apart"),
    ;

    companion object {
        fun of(key: String): CommonSpan = entries.firstOrNull { it.key == key } ?: Apart
    }
}
