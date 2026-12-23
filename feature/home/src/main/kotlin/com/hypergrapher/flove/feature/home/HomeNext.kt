package com.hypergrapher.flove.feature.home

import com.hypergrapher.flove.core.model.TodayCardState
import com.hypergrapher.flove.core.model.feed.CoupleDay
import com.hypergrapher.flove.core.model.feed.DayRule
import com.hypergrapher.flove.core.model.rituals.TonightStatus
import java.time.Instant
import java.time.ZoneId

/** The part of the day the hero greets with. */
enum class DayPart {
    Morning,
    Day,
    Evening,
    Night,
    ;

    companion object {
        private const val MORNING = 5
        private const val NOON = 12
        const val EVENING = 18
        private const val LATE = 23

        fun of(hour: Int): DayPart =
            when (hour) {
                in MORNING until NOON -> Morning
                in NOON until EVENING -> Day
                in EVENING until LATE -> Evening
                else -> Night
            }
    }
}

/** The one thing the hero suggests. It only picks among what the page below offers anyway. */
enum class HomeNext { StartQuestions, YourTurn, ContinueQuestions, RateDay, SeeAnswers, Appreciate }

private fun eveningByClock(hour: Int): Boolean = DayPart.of(hour).let { it == DayPart.Evening || it == DayPart.Night }

/**
 * The evening runs from 18:00 on this phone until the couple's next day starts (review design polish L2), so the day's
 * rating is not asked for a day that has only just begun. Without a day rule it ends at 05:00.
 */
fun eveningRuns(
    now: Instant,
    phone: ZoneId,
    rule: DayRule?,
): Boolean {
    val local = now.atZone(phone)
    if (rule == null) return eveningByClock(local.hour)
    var evening = local.toLocalDate().atTime(DayPart.EVENING, 0).atZone(phone)
    if (evening.toInstant().isAfter(now)) evening = evening.minusDays(1)
    return CoupleDay.nextStart(evening.toInstant(), rule).isAfter(now)
}

/**
 * My open questions come first. From the evening on it is the day's rating, as long as I have not rated. After that the
 * answers we can read, until I have opened them (review design polish L3), and while I wait for my partner, something
 * kind. Null until today's set is known, and when nothing is left to suggest.
 */
fun homeNext(state: HomeUiState): HomeNext? {
    val today = state.today ?: return null
    val evening = state.evening ?: eveningByClock(state.hour)
    val rated = state.tonight?.status.let { it == TonightStatus.WaitingForPartner || it == TonightStatus.BothDone }
    return when {
        today.state is TodayCardState.Continue -> HomeNext.ContinueQuestions
        today.state == TodayCardState.Start && today.partnerCount >= today.total -> HomeNext.YourTurn
        today.state == TodayCardState.Start -> HomeNext.StartQuestions
        evening && !rated -> HomeNext.RateDay
        today.state == TodayCardState.SeeAnswers -> HomeNext.SeeAnswers.takeUnless { today.answersSeen }
        else -> HomeNext.Appreciate
    }
}
