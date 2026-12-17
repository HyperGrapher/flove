package com.hypergrapher.flove.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class QuestionsTest {
    private fun item(
        position: Int,
        kind: QuestionKind = QuestionKind.PickOne,
        mine: Boolean = false,
        theirs: Boolean = false,
    ) = DailyItem("i$position", "s", position, "q$position", "k$position", kind, "Prompt", emptyList(), mine, theirs)

    private fun set(vararg items: DailyItem) = DailySet("s", LocalDate.of(2026, 12, 18), Instant.EPOCH, items.toList())

    @Test
    fun cardStateFollowsWhoAnswered() {
        assertEquals(CardState.Open, item(1).cardState)
        assertEquals(CardState.Open, item(1, theirs = true).cardState)
        assertEquals(CardState.Waiting, item(1, mine = true).cardState)
        assertEquals(CardState.Revealed, item(1, mine = true, theirs = true).cardState)
    }

    @Test
    fun partnerPlaceholderBecomesTheName() {
        assertEquals("What would Deniz pick?", "What would {partner} pick?".withPartner("Deniz"))
        assertEquals("No placeholder", "No placeholder".withPartner("Deniz"))
        assertEquals("Deniz and Deniz", "{partner} and {partner}".withPartner("Deniz"))
    }

    @Test
    fun theFirstOpenCardIsTheNextToExpand() {
        assertEquals(2, listOf(item(1, mine = true), item(2), item(3)).firstOpenPosition())
        assertEquals(1, listOf(item(3), item(1), item(2)).firstOpenPosition())
        assertNull(listOf(item(1, mine = true), item(2, mine = true)).firstOpenPosition())
    }

    @Test
    fun choiceAnswersMatchOnTheSameIndex() {
        fun answer(
            choice: Int?,
            text: String? = null,
        ) = Answer("s", "q", "u", choice, text)
        assertTrue(answersMatch(QuestionKind.Guess, answer(2), answer(2)))
        assertFalse(answersMatch(QuestionKind.PickOne, answer(1), answer(2)))
        assertTrue(answersMatch(QuestionKind.YesNo, answer(0), answer(0)))
    }

    @Test
    fun writeAnswersNeverMatch() {
        val same = Answer("s", "q", "u", null, "same words")
        assertFalse(answersMatch(QuestionKind.Write, same, same))
    }

    @Test
    fun todayCardStateStartContinueSeeAnswersAndWaiting() {
        val none = set(item(1), item(2), item(3), item(4))
        assertEquals(TodayCardState.Start, none.todayCardState())

        val some = set(item(1, mine = true), item(2), item(3), item(4))
        assertEquals(TodayCardState.Continue(1, 4), some.todayCardState())

        val waiting = set(*Array(4) { item(it + 1, mine = true) })
        assertEquals(TodayCardState.WaitingForPartner, waiting.todayCardState())

        val both = set(*Array(4) { item(it + 1, mine = true, theirs = true) })
        assertEquals(TodayCardState.SeeAnswers, both.todayCardState())
    }

    @Test
    fun anEmptySetStartsOver() {
        assertEquals(TodayCardState.Start, set().todayCardState())
    }

    @Test
    fun theDayRolloverDelayNeverGoesNegative() {
        val now = Instant.parse("2026-12-18T10:00:00Z")
        assertEquals(3_600_000L, millisUntil(Instant.parse("2026-12-18T11:00:00Z"), now))
        assertEquals(0L, millisUntil(Instant.parse("2026-12-18T09:00:00Z"), now))
    }

    @Test
    fun unknownKindsFallBackToWrite() {
        assertEquals(QuestionKind.Guess, QuestionKind.fromWire("guess"))
        assertEquals(QuestionKind.YesNo, QuestionKind.fromWire("yes_no"))
        assertEquals(QuestionKind.Write, QuestionKind.fromWire("something_new"))
    }
}
