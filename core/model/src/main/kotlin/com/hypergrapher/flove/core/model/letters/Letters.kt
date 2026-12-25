package com.hypergrapher.flove.core.model.letters

import java.time.Duration
import java.time.Instant

/** The longest title and body a letter keeps (the server enforces the same, docs/design/02-backend.md 4.8). */
const val LETTER_TITLE_MAX = 80
const val LETTER_BODY_MAX = 5000

/**
 * Letters a free sender may have that the partner has not opened yet (sealed or delivered, "any time" letters
 * included, D-157). A slot frees when the partner opens one. Premium removes the limit (07-premium.md).
 */
const val FREE_SEALED_LETTER_LIMIT = 3

/**
 * The "Open when…" presets. The key is the server's `occasion`; the server turns each into its trigger.
 * `date` and `anniversary` open at a chosen time, the mood presets when the receiver shares that mood, `anytime` at
 * once.
 */
enum class LetterOccasion(
    val key: String,
) {
    Date("date"),
    FeelSad("feel_sad"),
    MissMe("miss_me"),
    CantSleep("cant_sleep"),
    Anniversary("anniversary"),
    Anytime("anytime"),
    ;

    /** A letter that opens at a chosen date and time. */
    val needsDate: Boolean get() = this == Date || this == Anniversary

    companion object {
        fun fromKey(key: String?): LetterOccasion? = entries.firstOrNull { it.key == key }
    }
}

/** How a sealed letter opens: at a time, when the receiver shares a mood, or at once when sealed. */
enum class LetterTrigger(
    val key: String,
) {
    Date("date"),
    Mood("mood"),
    Anytime("anytime"),
    ;

    companion object {
        fun fromKey(key: String?): LetterTrigger = entries.firstOrNull { it.key == key } ?: Anytime
    }
}

/** A letter's lifecycle (`letters.status`). A draft is the sender's alone; the rest follow the server's order. */
enum class LetterStatus(
    val key: String,
) {
    Draft("draft"),
    Sealed("sealed"),
    Delivered("delivered"),
    Opened("opened"),
    ;

    companion object {
        /** An unknown status is treated as sealed: the text stays hidden, which is the safe reading. */
        fun fromKey(key: String?): LetterStatus = entries.firstOrNull { it.key == key } ?: Sealed
    }
}

/**
 * One letter as the list shows it. The text is not here: it is fetched only when the letter opens (or when the sender
 * edits a draft), so a sealed letter's text never sits in Room.
 */
data class Letter(
    val id: String,
    val fromUser: String,
    val toUser: String,
    val title: String,
    val occasion: LetterOccasion,
    val trigger: LetterTrigger,
    /** When a date letter opens; null for the others. */
    val openAt: Instant?,
    /** The moods that open a mood letter (`sad`, `bad_day`, ...); empty for the others. */
    val triggerMoods: List<String>,
    val status: LetterStatus,
    val sealedAt: Instant?,
    val deliveredAt: Instant?,
    val openedAt: Instant?,
    val createdAt: Instant,
) {
    val isDraft: Boolean get() = status == LetterStatus.Draft

    /** Waiting for its time or mood: sealed, its text still on the server. */
    val isWaiting: Boolean get() = status == LetterStatus.Sealed

    /** Delivered and not opened yet: the glowing "ready" state. */
    val isReady: Boolean get() = status == LetterStatus.Delivered

    val isOpened: Boolean get() = status == LetterStatus.Opened

    /**
     * The card state the list shows, as [me] sees it (H4). A letter to me that is delivered is ready to open; the same
     * letter in the sender's list is only "delivered": the sender has nothing to open.
     */
    fun cardState(
        me: String,
        now: Instant? = null,
    ): LetterCardState =
        when (status) {
            LetterStatus.Draft -> {
                LetterCardState.Draft
            }

            LetterStatus.Sealed -> {
                if (now != null &&
                    readableBy(me, now)
                ) {
                    LetterCardState.Ready
                } else {
                    LetterCardState.Waiting
                }
            }

            LetterStatus.Delivered -> {
                if (toUser == me) LetterCardState.Ready else LetterCardState.Delivered
            }

            LetterStatus.Opened -> {
                LetterCardState.Opened
            }
        }

    /** True for a letter I wrote. */
    fun isFrom(me: String): Boolean = fromUser == me

    /**
     * A letter to me whose text I may read now: delivered or opened, or a date letter whose time has come (the server
     * delivers it when it is opened, so it counts as ready before the job has run, L1).
     */
    fun readableBy(
        me: String,
        now: Instant,
    ): Boolean =
        toUser == me &&
            (
                isReady || isOpened ||
                    (isWaiting && trigger == LetterTrigger.Date && openAt != null && !openAt.isAfter(now))
            )
}

/**
 * How a letter card looks: a draft, waiting, ready to open (glowing, for the receiver), delivered and not opened yet
 * (for the sender) or already opened.
 */
enum class LetterCardState { Draft, Waiting, Ready, Delivered, Opened }

/** What a letter's countdown says, in the largest unit that fits (the UI words it, with plurals). */
sealed interface Countdown {
    data class Days(
        val days: Long,
        val hours: Long,
    ) : Countdown

    data class Hours(
        val hours: Long,
        val minutes: Long,
    ) : Countdown

    data class Minutes(
        val minutes: Long,
    ) : Countdown

    /** Less than a minute left: "any moment now". */
    data object Now : Countdown
}

object LetterCountdowns {
    private const val MINUTES_PER_HOUR = 60L
    private const val HOURS_PER_DAY = 24L

    /** The countdown to [openAt] as seen at [now]; a time already past is [Countdown.Now]. */
    fun of(
        openAt: Instant,
        now: Instant,
    ): Countdown {
        val remaining = Duration.between(now, openAt)
        if (remaining < Duration.ofMinutes(1)) return Countdown.Now
        val wholeHours = remaining.toHours()
        return when {
            wholeHours >= HOURS_PER_DAY -> {
                Countdown.Days(days = wholeHours / HOURS_PER_DAY, hours = wholeHours % HOURS_PER_DAY)
            }

            wholeHours >= 1 -> {
                Countdown.Hours(hours = wholeHours, minutes = remaining.toMinutes() % MINUTES_PER_HOUR)
            }

            else -> {
                // Rounded up, so a letter 10 minutes ahead says 10 minutes right up to its time.
                val minutes = (remaining.seconds + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE
                Countdown.Minutes(minutes = minutes.coerceAtMost(MINUTES_PER_HOUR - 1))
            }
        }
    }

    private const val SECONDS_PER_MINUTE = 60L
}

/** The rules the Writer and the server share: what a letter may hold before it is sealed. */
object LetterRules {
    /** Every reason a letter cannot be sealed yet. An empty set means it can. */
    fun problems(
        title: String,
        body: String,
        occasion: LetterOccasion,
        openAt: Instant?,
        now: Instant,
        hasPhoto: Boolean,
        premium: Boolean,
    ): Set<LetterProblem> =
        buildSet {
            val cleanTitle = title.trim()
            val cleanBody = body.trim()
            if (cleanTitle.isEmpty()) add(LetterProblem.TitleEmpty)
            if (cleanTitle.codePointCount(0, cleanTitle.length) > LETTER_TITLE_MAX) add(LetterProblem.TitleTooLong)
            if (cleanBody.isEmpty()) add(LetterProblem.BodyEmpty)
            if (cleanBody.codePointCount(0, cleanBody.length) > LETTER_BODY_MAX) add(LetterProblem.BodyTooLong)
            if (occasion.needsDate) {
                when {
                    openAt == null -> add(LetterProblem.DateMissing)
                    !openAt.isAfter(now) -> add(LetterProblem.DateInPast)
                }
            }
            if (hasPhoto && !premium) add(LetterProblem.PhotoNeedsPremium)
        }

    /** Sealed letters one sender may keep waiting at once; null when Premium removes the limit. */
    fun sealedLimit(premium: Boolean): Int? = if (premium) null else FREE_SEALED_LETTER_LIMIT
}

/** Why a letter cannot be sealed yet; the Writer shows the first one next to its field. */
enum class LetterProblem {
    TitleEmpty,
    TitleTooLong,
    BodyEmpty,
    BodyTooLong,
    DateMissing,
    DateInPast,
    PhotoNeedsPremium,
}

/** The text of a letter the receiver may read (after delivery) or the sender edits (a draft). */
data class LetterBody(
    val letterId: String,
    val body: String,
    /** The storage path of the photo in `couple-media`, or null. */
    val photoPath: String?,
    /** Its song, one of Our songs (or still closed with the letter). */
    val songId: String? = null,
)

/** The letter lists the screens show: "For you" (to me, not drafts) and "From you" (all of mine, drafts included). */
object LetterSections {
    /** Ready first, then waiting (soonest first), then opened (newest first). */
    fun forYou(
        letters: List<Letter>,
        me: String,
    ): List<Letter> =
        letters
            .filter { it.toUser == me && !it.isDraft }
            .sortedWith(
                compareBy<Letter>(
                    { rank(it) },
                    { if (it.isWaiting) (it.openAt ?: it.sealedAt)?.toEpochMilli() else null },
                    { -(it.openedAt ?: it.deliveredAt ?: it.createdAt).toEpochMilli() },
                ),
            )

    /** Drafts first (they need finishing), then my letters newest first. */
    fun fromYou(
        letters: List<Letter>,
        me: String,
    ): List<Letter> =
        letters
            .filter { it.fromUser == me }
            .sortedWith(compareBy<Letter> { if (it.isDraft) 0 else 1 }.thenByDescending { it.createdAt })

    private fun rank(letter: Letter): Int =
        when {
            letter.isReady -> 0
            letter.isWaiting -> 1
            else -> 2
        }
}
