package com.hypergrapher.flove.core.model.rituals

import java.time.Instant
import java.time.LocalDate

/**
 * Limits from docs/design/02-backend.md §4.5 and 04-screens.md. The server enforces them; the phone uses the same
 * numbers to show counts and to pick the right message.
 */
object RitualLimits {
    const val MOOD_NOTE_MAX = 140
    const val LINE_MAX = 280
    const val APPRECIATION_MAX = 280
    const val FREE_APPRECIATIONS_PER_DAY = 5
    const val NUDGES_PER_DAY = 20
    const val NUDGE_SPACING_SECONDS = 30L

    /** The ritual reminder default: 21:00, as minutes after midnight in the account's time zone. */
    const val DEFAULT_REMINDER_MINUTE = 21 * 60
}

/** The mood keys the server stores (`moods.mood`, 12 values). */
object MoodKeys {
    val all: List<String> =
        listOf(
            "happy",
            "sad",
            "stressed",
            "tired",
            "excited",
            "calm",
            "anxious",
            "loved",
            "miss_you",
            "cant_sleep",
            "bad_day",
            "need_boost",
        )

    /** `MissYou` becomes `miss_you`: the key for a Kotlin enum name. */
    fun fromEnumName(name: String): String = name.replace(Regex("(?<=[a-z])(?=[A-Z])"), "_").lowercase()
}

data class MyRating(
    val rating: Int,
    val line: String?,
)

data class PartnerRating(
    val rating: Int,
    val line: String?,
)

/**
 * `tonight_state()` for the caller: today's couple day, my rating, whether the partner has rated and the partner's
 * rating only once I have rated too (the reveal rule). Moods are not part of it: see [FeelingsState].
 */
data class TonightState(
    val day: LocalDate,
    val myRating: MyRating?,
    val partnerRated: Boolean,
    val partnerRatedAt: Instant?,
    val partnerRating: PartnerRating?,
) {
    /** The partner's rating is visible (both rated). */
    val revealed: Boolean get() = myRating != null && partnerRating != null

    val status: TonightStatus
        get() =
            when {
                myRating == null && partnerRated -> TonightStatus.PartnerRatedFirst
                myRating == null -> TonightStatus.NotRated
                partnerRated -> TonightStatus.BothDone
                else -> TonightStatus.WaitingForPartner
            }
}

/** The Home card's state (04-screens.md, 04-home.html): what the Tonight card says. */
enum class TonightStatus {
    /** I have not rated yet and the partner has not either. */
    NotRated,

    /** The partner rated first: "Deniz already rated. You'll see it after yours." */
    PartnerRatedFirst,

    /** I rated; the partner has not yet. */
    WaitingForPartner,

    /** Both rated: both ratings are revealed. */
    BothDone,
}

/** Why a nudge was refused, from the server's `LIMIT_REACHED` detail. */
enum class NudgeRefusal {
    /** Sent less than 30 seconds ago: a gentle "Give it a moment". */
    TooSoon,

    /** The 20 nudges of today are used up. */
    DailyLimit,
    ;

    companion object {
        fun fromKind(kind: String): NudgeRefusal? =
            when (kind) {
                "nudge_pace" -> TooSoon
                "nudges" -> DailyLimit
                else -> null
            }
    }
}

/** One of my own ratings, for "Needs you" on this phone (the last two days are kept current). */
data class OwnDayRating(
    val day: LocalDate,
    val rating: Int,
    val line: String?,
    val mood: String?,
)

/** What `send_nudge` returns: today's count after this nudge, and the daily limit. */
data class NudgeResult(
    val sentToday: Int,
    val limit: Int,
)

/** A shared feeling (`moods` row): the mood key, when it was shared and when it stops counting. */
data class Feeling(
    val mood: String,
    val createdAt: Instant,
    val expiresAt: Instant,
) {
    fun activeAt(now: Instant): Boolean = now.isBefore(expiresAt)
}

/**
 * `feelings_state()`: what each of us shares right now. A feeling is active for 12 hours or until the next couple day
 * starts, whichever comes first (the server computes `expiresAt`).
 */
data class FeelingsState(
    val mine: Feeling? = null,
    val partner: Feeling? = null,
) {
    /** The same state without the feelings that have expired at [now]. */
    fun activeAt(now: Instant): FeelingsState =
        FeelingsState(mine?.takeIf { it.activeAt(now) }, partner?.takeIf { it.activeAt(now) })

    /** The earliest expiry after [now], or null when nothing is active: the moment to look again. */
    fun nextExpiry(now: Instant): Instant? =
        listOfNotNull(mine, partner).map { it.expiresAt }.filter { it.isAfter(now) }.minOrNull()
}

/**
 * One note of the Jar (`appreciations` row). [fromUser] and [toUser] are profile ids; [heartedAt] is set once the
 * recipient has hearted it.
 */
data class Appreciation(
    val id: String,
    val fromUser: String,
    val toUser: String,
    val body: String,
    val day: LocalDate,
    val heartedAt: Instant?,
    val createdAt: Instant,
)
