package com.hypergrapher.flove.feature.home

import com.hypergrapher.flove.core.model.TodayCardState
import com.hypergrapher.flove.core.model.rituals.TonightStatus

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
        private const val EVENING = 18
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

/**
 * My open questions come first. From the evening on it is the day's rating, as long as I have not rated. After that the
 * answers we can read, and while I wait for my partner, something kind. Null until today's set is known.
 */
fun homeNext(state: HomeUiState): HomeNext? {
    val today = state.today ?: return null
    val evening = DayPart.of(state.hour).let { it == DayPart.Evening || it == DayPart.Night }
    val rated = state.tonight?.status.let { it == TonightStatus.WaitingForPartner || it == TonightStatus.BothDone }
    return when {
        today.state is TodayCardState.Continue -> HomeNext.ContinueQuestions
        today.state == TodayCardState.Start && today.partnerCount >= today.total -> HomeNext.YourTurn
        today.state == TodayCardState.Start -> HomeNext.StartQuestions
        evening && !rated -> HomeNext.RateDay
        today.state == TodayCardState.SeeAnswers -> HomeNext.SeeAnswers
        else -> HomeNext.Appreciate
    }
}
