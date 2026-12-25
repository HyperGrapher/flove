package com.hypergrapher.flove.core.model.music

import com.hypergrapher.flove.core.model.games.GameDay
import com.hypergrapher.flove.core.model.games.GameTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.sqrt

/** A recording: where it is stored, how long it is, and its drawing (0 to 100 per bar). */
@Serializable
data class HumSound(
    val path: String,
    @SerialName("duration_ms") val durationMs: Int = 0,
    val peaks: List<Int> = emptyList(),
)

@Serializable
enum class RoundStatus {
    @SerialName("sent")
    Sent,

    @SerialName("guessed")
    Guessed,

    @SerialName("done")
    Done,
}

/** What the hummer says about a guess that isn't the exact title. */
@Serializable
enum class RoundVerdict(
    val key: String,
) {
    @SerialName("yes")
    Yes("yes"),

    @SerialName("close")
    Close("close"),

    @SerialName("no")
    No("no"),
}

/**
 * One guessing round (docs/design/14-music.md 6), in the shape `round_list` answers with. [title] and [artist] are null
 * for the guesser until the guess; the server doesn't send them earlier.
 */
@Serializable
data class GuessRound(
    val id: String,
    val kind: String = KIND_HUM,
    val sender: String,
    val guesser: String,
    val status: RoundStatus,
    /** Null once the recording is deleted. */
    val path: String? = null,
    @SerialName("duration_ms") val durationMs: Int? = null,
    val peaks: List<Int>? = null,
    @SerialName("has_hint") val hasHint: Boolean = false,
    /** Null for the guesser until they open it. */
    val hint: String? = null,
    @SerialName("hint_opened_at") val hintOpenedAt: GameTime? = null,
    val title: String? = null,
    val artist: String? = null,
    val guess: String? = null,
    @SerialName("gave_up") val gaveUp: Boolean = false,
    val verdict: RoundVerdict? = null,
    val saved: Boolean = false,
    /** A clip: where it starts, how long it is, and how often "5 more seconds" was used (M21E). */
    @SerialName("start_ms") val startMs: Long = 0,
    @SerialName("clip_ms") val clipMs: Long = 0,
    @SerialName("extra_used") val extraUsed: Int = 0,
    /** The song of a clip, once I may know it. */
    val card: SongCard? = null,
    @SerialName("sent_at") val sentAt: GameTime,
) {
    val sound: HumSound?
        get() = path?.let { HumSound(it, durationMs ?: 0, peaks.orEmpty()) }

    val isClip: Boolean get() = kind == KIND_CLIP

    /** How long the clip is by now. */
    val clipLengthMs: Long get() = clipMs + extraUsed * ClipRules.EXTRA_MS

    val hintUsed: Boolean get() = hintOpenedAt != null

    /** What the round asks of the person [me]. */
    fun stage(me: String): RoundStage =
        when (status) {
            RoundStatus.Sent -> if (guesser == me) RoundStage.Guess else RoundStage.Wait
            RoundStatus.Guessed -> if (sender == me) RoundStage.Judge else RoundStage.Asked
            RoundStatus.Done -> RoundStage.Result
        }

    /** It is my move: I can guess, or say whether the guess counts. */
    fun waitsFor(me: String): Boolean = stage(me).let { it == RoundStage.Guess || it == RoundStage.Judge }

    companion object {
        const val KIND_HUM = "hum"
        const val KIND_CLIP = "clip"
    }
}

enum class RoundStage {
    /** I listen and guess. */
    Guess,

    /** I sent it; the guess is open. */
    Wait,

    /** I guessed; the sender says whether it counts. */
    Asked,

    /** I sent it and say whether the guess counts. */
    Judge,
    Result,
}

/** Hums of this week; [limit] is null with Flove Premium. */
@Serializable
data class HumWeek(
    val used: Int,
    val limit: Int? = null,
    @SerialName("next_monday") val nextMonday: GameDay,
) {
    val full: Boolean get() = limit != null && used >= limit
}

@Serializable
data class RoundList(
    val week: HumWeek,
    /** My partner's Spotify can start songs, so a clip can be heard there. */
    @SerialName("partner_can_play") val partnerCanPlay: Boolean = false,
    val rounds: List<GuessRound> = emptyList(),
)

/** A hum that is ready to be sent. [id] stays the same however often the upload is tried. */
@Serializable
data class HumDraft(
    val id: String,
    val title: String,
    val artist: String?,
    val hint: String?,
    val durationMs: Int,
    val peaks: List<Int>,
)

/** Why a hum is still on this phone. */
@Serializable
enum class HumProblem {
    /** It goes out as soon as there is a connection. */
    None,

    /** This week's hums are used up. */
    Limit,

    /** It didn't work and nothing tries again by itself. */
    Failed,
}

/** A [HumDraft] as it waits on the phone beside its recording. */
@Serializable
data class HumNote(
    val owner: String,
    val draft: HumDraft,
    val madeAt: GameTime,
    val problem: HumProblem = HumProblem.None,
)

object HumRules {
    const val MAX_MS = 10_000

    /** Shorter than this was a slip of the finger. */
    const val MIN_MS = 1_000
    const val TEXT_MAX = 80
    const val BARS = 40
    private const val LOUDEST = 32_767f
    private const val FULL = 100

    /** Quiet enough to look like silence, but still a bar. */
    private const val LOWEST = 6

    /** How high a bar is for what the microphone measured, 0 to 100. The root lifts quiet humming. */
    fun level(amplitude: Int): Int =
        (sqrt(amplitude.coerceIn(0, LOUDEST.toInt()) / LOUDEST) * FULL).toInt().coerceIn(LOWEST, FULL)

    /** The drawing of a whole recording: [BARS] bars at most, the loudest one at full height. */
    fun peaks(levels: List<Int>): List<Int> {
        if (levels.isEmpty()) return listOf(LOWEST)
        val bars = minOf(BARS, levels.size)
        val highest =
            List(bars) { i ->
                val from = i * levels.size / bars
                levels.subList(from, maxOf(from + 1, (i + 1) * levels.size / bars)).max()
            }
        val top = highest.max().coerceAtLeast(1)
        return highest.map { (it * FULL / top).coerceIn(LOWEST, FULL) }
    }
}
