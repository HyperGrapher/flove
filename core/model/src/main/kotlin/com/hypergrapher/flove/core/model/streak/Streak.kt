package com.hypergrapher.flove.core.model.streak

import java.time.LocalDate

/** How a couple day ended for the streak (`streak_days.status`). */
enum class StreakDayStatus { Done, Frozen, Missed }

/**
 * One day of the streak strip. [status] is null while the day is still open (today, before both of us acted) or not
 * settled yet.
 */
data class StreakDay(
    val day: LocalDate,
    val status: StreakDayStatus?,
)

/** Today so far: whether each of us has acted, and whether the day already counts. */
data class StreakToday(
    val day: LocalDate,
    val meDone: Boolean,
    val partnerDone: Boolean,
    val done: Boolean,
)

/**
 * `streak_state()` for the couple (docs/design/02-backend.md §4.6). [days] are the last seven couple days, oldest
 * first, the last one today. [freezesLeft] is this ISO week's freezes (1 free, 2 premium) and [freezesMax] the
 * week's total.
 */
data class StreakState(
    val current: Int,
    val longest: Int,
    val freezesLeft: Int,
    val freezesMax: Int,
    val days: List<StreakDay>,
    val today: StreakToday,
)

/** `couple_stats()`: things the two of us did together, as counts. */
data class CoupleStats(
    val questionsRevealed: Int,
    val answersCompared: Int,
    val answersMatched: Int,
    val daysRatedTogether: Int,
    val notesInJar: Int,
)
