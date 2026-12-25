package com.hypergrapher.flove.core.model.music

import java.time.Duration
import java.time.Instant

/** A song that Spotify can be asked to start, with the name and cover Flove shows for it. */
data class PlayableSong(
    override val ref: SongRef,
    override val ownTitle: String? = null,
    override val ownArtist: String? = null,
    override val track: Track? = null,
    /** Its row in Our songs; null for a Song of the moment. The mini player opens this page. */
    val songId: String? = null,
) : NamedSong

fun Song.playable() = PlayableSong(ref, ownTitle, ownArtist, track, id)

fun MomentSong.playable() = PlayableSong(ref, ownTitle, ownArtist, track)

/** Spotify's player on this phone, as it was [at] a moment. */
data class SpotifyPlayer(
    /** Null for a podcast, an advert or a file of the phone. */
    val ref: SongRef?,
    val title: String,
    val artist: String?,
    val lengthMs: Long,
    val positionMs: Long,
    val at: Instant,
    val playing: Boolean,
    val canSkipNext: Boolean = true,
    val canSkipPrevious: Boolean = true,
    val canSeek: Boolean = true,
) {
    fun positionAt(now: Instant): Long {
        val gone = if (playing) Duration.between(at, now).toMillis().coerceAtLeast(0) else 0
        return (positionMs + gone).coerceAtMost(lengthMs)
    }
}

/** What stands between Flove and the Spotify app on this phone. */
sealed interface SpotifyLink {
    /** Not connected right now, for whatever reason. */
    data object Off : SpotifyLink

    data object Connecting : SpotifyLink

    /** [canPlay]: this account may start a chosen song (Spotify Premium). Spotify says so, nobody is asked. */
    data class Connected(
        val canPlay: Boolean,
    ) : SpotifyLink
}

/** Why Spotify could not be connected or did not play. Each has its own sentence. */
enum class SpotifyProblem {
    NotInstalled,
    SignedOut,
    Offline,
    SaidNo,

    /** Spotify refused Flove itself: this account is not in the dashboard's list, or the build's key is not. */
    NotAllowed,
    Update,
    Failed,
}

/** What a tap on Play does on this phone (docs/design/14-music.md 5.8). */
enum class PlayWay {
    /** Spotify starts the song, steered from here. */
    Here,

    /** Spotify could, but was never connected: the tap offers that first. */
    Connect,

    /** The song's page opens in Spotify, and Spotify decides how it plays. */
    InSpotify,

    /** No Spotify on this phone: the song's page in the browser. */
    InBrowser,
}

/** Everything the screens show about playing. */
data class Playback(
    val way: PlayWay = PlayWay.InBrowser,
    val installed: Boolean = false,
    /** This build has Spotify's client id. Without it Play opens Spotify and nothing can be connected. */
    val configured: Boolean = false,
    /** The person's switch "Connect Spotify". */
    val wanted: Boolean = false,
    val link: SpotifyLink = SpotifyLink.Off,
    val player: SpotifyPlayer? = null,
    /** The song Flove started, for as long as Spotify plays it. */
    val song: PlayableSong? = null,
    /** What Flove put behind it. */
    val next: PlayableSong? = null,
    /** The mini player was closed; the music goes on. */
    val barClosed: Boolean = false,
    val problem: SpotifyProblem? = null,
) {
    val connected: Boolean get() = link is SpotifyLink.Connected
    val canPlay: Boolean get() = (link as? SpotifyLink.Connected)?.canPlay == true
    val barVisible: Boolean get() = song != null && player != null && !barClosed

    /** [ref] is the song in Spotify's player, whoever started it. */
    fun isOn(ref: SongRef): Boolean = connected && (song?.ref == ref || (song == null && player?.ref == ref))

    fun isOn(song: NamedSong): Boolean = isOn(song.ref) || song.spotifyRef?.let(::isOn) == true

    fun isPlaying(song: NamedSong): Boolean = isOn(song) && player?.playing == true

    fun isPlaying(ref: SongRef): Boolean = isOn(ref) && player?.playing == true
}

object PlaybackRules {
    /** How many songs stand in Spotify's queue, so it goes on for a while with Flove closed. */
    const val AHEAD = 5

    /**
     * Spotify may play another release of the same song where the asked one is not licensed ("relinking"), so an equal
     * title counts too.
     */
    fun same(
        song: PlayableSong,
        player: SpotifyPlayer,
    ): Boolean =
        song.spotifyRef == player.ref ||
            listOfNotNull(song.title, song.track?.title, song.track?.spotify?.title)
                .any { it.trim().equals(player.title.trim(), ignoreCase = true) }
}
