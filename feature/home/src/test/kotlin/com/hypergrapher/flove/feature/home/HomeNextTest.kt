package com.hypergrapher.flove.feature.home

import com.hypergrapher.flove.core.model.TodayCardState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeNextTest {
    private fun next(
        card: TodayCardState,
        partner: Int = 0,
        hour: Int = 10,
    ) = homeNext(HomeUiState(today = TodayCardUi(card, 0, partner, 4), hour = hour))

    @Test
    fun nothingIsSuggestedBeforeTodayIsKnown() = assertNull(homeNext(HomeUiState()))

    @Test
    fun myOpenQuestionsComeFirstAlsoInTheEvening() {
        assertEquals(HomeNext.StartQuestions, next(TodayCardState.Start, hour = 21))
        assertEquals(HomeNext.YourTurn, next(TodayCardState.Start, partner = 4))
    }

    @Test
    fun theDayIsRatedFromTheEveningOn() {
        assertEquals(HomeNext.SeeAnswers, next(TodayCardState.SeeAnswers, hour = 17))
        assertEquals(HomeNext.RateDay, next(TodayCardState.SeeAnswers, hour = 18))
        assertEquals(HomeNext.RateDay, next(TodayCardState.SeeAnswers, hour = 1))
    }

    @Test
    fun theGreetingFollowsTheHour() {
        val parts = listOf(4, 5, 12, 18, 23).map(DayPart::of)
        assertEquals(
            listOf(DayPart.Night, DayPart.Morning, DayPart.Day, DayPart.Evening, DayPart.Night),
            parts,
        )
    }
}
