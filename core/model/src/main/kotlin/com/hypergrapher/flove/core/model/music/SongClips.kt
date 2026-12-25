package com.hypergrapher.flove.core.model.music

import com.hypergrapher.flove.core.model.games.GameDay
import com.hypergrapher.flove.core.model.games.GameTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A song as the games show it (docs/design/14-music.md 6.2): its name, its cover, and what Spotify has to play. */
@Serializable
data class SongCard(
    val service: String,
    @SerialName("external_id") val externalId: String,
    @SerialName("title") val name: String? = null,
    @SerialName("artist") val by: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("cover_w") val coverWidth: Int? = null,
    @SerialName("cover_h") val coverHeight: Int? = null,
    /** Null when Spotify doesn't have it. */
    @SerialName("spotify_id") val spotifyId: String? = null,
) : NamedSong {
    override val ref: SongRef get() = SongRef(SongService.of(service) ?: SongService.Spotify, externalId)
    override val ownTitle: String? get() = name
    override val ownArtist: String? get() = by
    override val track: Track?
        get() {
            val title = name ?: return null
            // a song of YouTube Music brings its Spotify version along
            val version = spotifyId?.takeIf { it != externalId }?.let { SpotifyVersion(it, sure = true, title, by) }
            return Track(title, by, coverUrl, coverWidth, coverHeight, spotify = version)
        }

    fun playable(songId: String? = null) = PlayableSong(ref, ownTitle, ownArtist, track, songId)
}

/** A clip that is ready to be sent. [id] stays the same however often it is tried. */
data class ClipDraft(
    val id: String,
    val spotifyId: String,
    val title: String,
    val artist: String?,
    val hint: String?,
    val startMs: Long,
    val lengthMs: Long,
)

/** What Spotify needs to play a clip. It names no song. */
@Serializable
data class SongClip(
    @SerialName("spotify_id") val spotifyId: String,
    @SerialName("start_ms") val startMs: Long = 0,
    @SerialName("clip_ms") val lengthMs: Long,
) {
    val ref: SongRef get() = SongRef(SongService.Spotify, spotifyId)
}

object ClipRules {
    val LENGTHS = listOf(5_000L, 10_000L, 20_000L)
    const val EXTRA_MS = 5_000L
    const val EXTRA_MAX = 2

    /** The bar moves in whole seconds. */
    const val STEP_MS = 1_000L

    /** How far a tap on "earlier" or "later" goes while the song's length isn't known. */
    const val JUMP_MS = 10_000L

    /** What "Who sent it?" plays of each song: ten seconds from behind its beginning. */
    const val WHO_START_MS = 30_000L
    const val WHO_MS = 10_000L

    /** The last place a clip of [windowMs] can start in a song of [songMs]; null: the song's length isn't known. */
    fun start(
        wanted: Long,
        windowMs: Long,
        songMs: Long?,
    ): Long {
        val last = songMs?.let { (it - windowMs).coerceAtLeast(0) } ?: LONGEST
        return (wanted.coerceIn(0, last) / STEP_MS) * STEP_MS
    }

    private const val LONGEST = 3_600_000L
}

/** My answer to one song of "Who sent it?". */
@Serializable
data class WhoAnswer(
    val who: String,
    val month: GameDay,
)

@Serializable
data class WhoQuestion(
    @SerialName("song_id") val songId: String,
    @SerialName("shared_by") val sharedBy: String,
    val note: String? = null,
    val card: SongCard,
    /** The first day of the month it was sent in. */
    val month: GameDay,
    /** Three to choose from, the oldest first. */
    val months: List<GameDay>,
) {
    fun rightWho(answer: WhoAnswer?): Boolean = answer?.who == sharedBy

    fun rightMonth(answer: WhoAnswer?): Boolean = answer?.month == month
}

/** One round of five songs, in the shape `who_list` answers with. My partner's [answers] come after mine. */
@Serializable
data class WhoRound(
    val id: String,
    @SerialName("started_by") val startedBy: String,
    @SerialName("created_at") val createdAt: GameTime,
    val questions: List<WhoQuestion>,
    /** Who has played. */
    val answered: List<String> = emptyList(),
    val answers: Map<String, Map<String, WhoAnswer>> = emptyMap(),
) {
    fun waitsFor(me: String): Boolean = me !in answered

    fun open(partner: String): Boolean = partner !in answered

    fun answer(
        user: String,
        question: WhoQuestion,
    ): WhoAnswer? = answers[user]?.get(question.songId)

    fun people(user: String): Int = questions.count { it.rightWho(answer(user, it)) }

    fun months(user: String): Int = questions.count { it.rightMonth(answer(user, it)) }
}

@Serializable
data class WhoList(
    /** How many songs of ours can be asked about, and how many it takes. */
    val songs: Int,
    val needed: Int,
    val rounds: List<WhoRound> = emptyList(),
) {
    val enough: Boolean get() = songs >= needed
}
