package com.hypergrapher.flove.feature.home

import com.hypergrapher.flove.core.model.TodayCardState
import com.hypergrapher.flove.core.model.feed.DayRule
import com.hypergrapher.flove.core.model.rituals.MyRating
import com.hypergrapher.flove.core.model.rituals.TonightState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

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

    /** Whether the evening runs at [hour]:[minute] on a phone in the couple's zone. */
    private fun evening(
        dayStart: Int,
        hour: Int,
        minute: Int = 0,
    ): Boolean {
        val zone = ZoneId.of("Europe/Berlin")
        val now =
            LocalDate
                .of(2026, 12, 16)
                .atTime(hour, minute)
                .atZone(zone)
                .toInstant()
        return eveningRuns(now, zone, DayRule(zone, dayStart))
    }

    private fun nextAt(
        dayStart: Int,
        hour: Int,
    ) = homeNext(
        HomeUiState(
            today = TodayCardUi(TodayCardState.SeeAnswers, 4, 4, 4),
            hour = hour,
            evening = evening(dayStart, hour),
        ),
    )

    // review design polish L2
    @Test
    fun theEveningEndsWhenTheCoupleDayStarts() {
        val early = 3 * 60
        assertEquals(HomeNext.SeeAnswers, nextAt(early, 17))
        assertEquals(HomeNext.RateDay, nextAt(early, 18))
        assertEquals(HomeNext.RateDay, nextAt(early, 2))
        assertEquals(HomeNext.SeeAnswers, nextAt(early, 3))
        assertEquals(HomeNext.SeeAnswers, nextAt(early, 4))
        val late = 11 * 60
        assertEquals(HomeNext.RateDay, nextAt(late, 4))
        assertEquals(HomeNext.RateDay, nextAt(late, 10))
        assertEquals(HomeNext.SeeAnswers, nextAt(late, 11))
        assertEquals(HomeNext.RateDay, nextAt(late, 23))
        // midnight as the day start, and a start between two full hours
        assertTrue(evening(0, 23, 59))
        assertFalse(evening(0, 0))
        assertTrue(evening(3 * 60 + 30, 3, 29))
        assertFalse(evening(3 * 60 + 30, 3, 30))
    }

    // review design polish L3
    @Test
    fun answersIHaveOpenedAreNotSuggestedAgain() {
        val seen = TodayCardUi(TodayCardState.SeeAnswers, 4, 4, 4, answersSeen = true)
        val rated = TonightState(LocalDate.of(2026, 12, 16), MyRating(4, null), false, null, null)
        assertNull(homeNext(HomeUiState(today = seen, hour = 10)))
        assertEquals(HomeNext.RateDay, homeNext(HomeUiState(today = seen, hour = 20)))
        assertNull(homeNext(HomeUiState(today = seen, hour = 20, tonight = rated)))
        assertEquals(
            HomeNext.SeeAnswers,
            homeNext(HomeUiState(today = seen.copy(answersSeen = false), hour = 20, tonight = rated)),
        )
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
