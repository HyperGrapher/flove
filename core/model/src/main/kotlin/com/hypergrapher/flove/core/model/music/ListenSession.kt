package com.hypergrapher.flove.core.model.music

import java.time.Duration
import java.time.Instant
import kotlin.math.abs

enum class ListenState { Invited, Waiting, On, Over }

/** A song of the evening: the one that is on, or one of "Up next". */
data class ListenSong(
    val id: String,
    val addedBy: String,
    val card: SongCard,
    val durationMs: Long? = null,
) {
    val playable: PlayableSong
        get() = card.playable().let { it.copy(track = it.track?.copy(durationMs = durationMs)) }
}

/**
 * "Listen together" as the server knows it (docs/design/14-music.md 8): which song, and where it was at [changedAt] by
 * the server's clock. Each phone works out the rest.
 */
data class ListenSession(
    val id: String,
    val state: ListenState,
    val startedBy: String,
    val createdAt: Instant,
    val song: ListenSong,
    val queue: List<ListenSong> = emptyList(),
    val positionMs: Long = 0,
    val playing: Boolean = false,
    /** A moment ahead when both phones are to begin together. */
    val changedAt: Instant,
    val changedBy: String? = null,
    /** One more with every change. */
    val seq: Int = 1,
    /** Whose phone is there. */
    val here: Set<String> = emptySet(),
    /** Whose Spotify can start songs. */
    val canPlay: Set<String> = emptySet(),
    val played: Int = 0,
    val beganAt: Instant? = null,
    val endedAt: Instant? = null,
    val endedBy: String? = null,
) {
    /** Both said yes, and nobody has left. */
    val joined: Boolean get() = state == ListenState.Waiting || state == ListenState.On

    /** Where the song is at [now], the server's time. */
    fun positionAt(now: Instant): Long {
        val gone = if (playing) Duration.between(changedAt, now).toMillis().coerceAtLeast(0) else 0
        return (positionMs + gone).coerceAtMost(song.durationMs ?: Long.MAX_VALUE)
    }

    /** The song is over at [now], by its own length or by the one Spotify named. */
    fun isThrough(
        now: Instant,
        lengthMs: Long?,
    ): Boolean {
        val length = song.durationMs ?: lengthMs ?: return false
        return state == ListenState.On && playing && positionAt(now) >= length - END_MS
    }

    /** An invitation of my partner that still counts. */
    fun invites(
        me: String?,
        now: Instant,
    ): Boolean = state == ListenState.Invited && startedBy != me && Duration.between(createdAt, now) < INVITATION

    /** Minutes we heard together. */
    val minutes: Int
        get() {
            val from = beganAt ?: return 0
            return Duration.between(from, endedAt ?: return 0).toMinutes().toInt()
        }

    /** [other] just arrived. An answer that was overtaken on its way doesn't count. */
    fun orNewer(other: ListenSession): ListenSession = if (other.id == id && other.seq < seq) this else other

    companion object {
        val INVITATION: Duration = Duration.ofMinutes(15)

        /** Spotify goes to its next song by itself, so ours has to come a little earlier. */
        private const val END_MS = 400L
    }
}

/** What to tell Spotify on this phone, so that both hear the same (docs/design/14-music.md 8). */
sealed interface StepMove {
    data object Stay : StepMove

    data object Resume : StepMove

    data object Pause : StepMove

    data class Seek(
        val positionMs: Long,
    ) : StepMove
}

/** What a person did in Spotify itself; my partner's phone follows. */
sealed interface SpotifyDid {
    data class Paused(
        val positionMs: Long,
    ) : SpotifyDid

    data class Played(
        val positionMs: Long,
    ) : SpotifyDid

    data class Jumped(
        val positionMs: Long,
    ) : SpotifyDid

    data object OtherSong : SpotifyDid
}

object StepRules {
    /** Less than this is not heard as two songs. */
    const val OFF_MS = 1_500L

    /** Right after a change the place is set more closely. */
    const val OFF_AFTER_CHANGE_MS = 400L
    val BETWEEN: Duration = Duration.ofSeconds(10)

    /** A jump that no phone makes by itself. */
    const val JUMP_MS = 3_000L

    /**
     * The next move, for a [player] that has the right song. [now] is the server's time, [local] this phone's.
     * [settled]: the last change was followed already, so only a real drift counts, and not too often.
     */
    @Suppress("LongParameterList") // what the decision depends on, and nothing else
    fun move(
        session: ListenSession,
        player: SpotifyPlayer,
        now: Instant,
        local: Instant,
        settled: Boolean,
        sinceSeek: Duration,
    ): StepMove {
        val off = abs(player.positionAt(local) - session.positionAt(now))
        val limit = if (settled) OFF_MS else OFF_AFTER_CHANGE_MS
        val tooSoon = settled && (!session.playing || sinceSeek < BETWEEN)
        return when {
            session.playing && now.isBefore(session.changedAt) -> StepMove.Stay
            session.playing && !player.playing -> StepMove.Resume
            !session.playing && player.playing -> StepMove.Pause
            off <= limit || tooSoon -> StepMove.Stay
            else -> StepMove.Seek(session.positionAt(now))
        }
    }

    /** What [player] says that Flove didn't ask for. [before] is what Spotify said last. */
    fun noticed(
        session: ListenSession,
        before: SpotifyPlayer?,
        player: SpotifyPlayer,
    ): SpotifyDid? {
        val jump =
            before?.takeIf { it.ref == player.ref }?.let { abs(player.positionMs - it.positionAt(player.at)) } ?: 0
        return when {
            !PlaybackRules.same(session.song.playable, player) -> SpotifyDid.OtherSong
            player.playing && !session.playing -> SpotifyDid.Played(player.positionMs)
            !player.playing && session.playing -> SpotifyDid.Paused(player.positionMs)
            jump > JUMP_MS -> SpotifyDid.Jumped(player.positionMs)
            else -> null
        }
    }
}
