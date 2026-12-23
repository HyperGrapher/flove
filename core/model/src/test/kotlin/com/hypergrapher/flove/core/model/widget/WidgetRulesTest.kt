package com.hypergrapher.flove.core.model.widget

import com.hypergrapher.flove.core.model.Couple
import com.hypergrapher.flove.core.model.DailyItem
import com.hypergrapher.flove.core.model.DailySet
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.Profile
import com.hypergrapher.flove.core.model.QuestionKind
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.rituals.Feeling
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class WidgetRulesTest {
    private val zone = ZoneId.of("Europe/Berlin")

    private fun at(
        day: Int,
        hour: Int,
        minute: Int = 0,
    ): Instant = ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone).toInstant()

    private val now = at(16, 18)
    private val couple =
        Couple("c", zone.id, dayStart = 180, LocalDate.of(2025, 10, 30), true, PremiumSource.None, null)

    private val facts = WidgetFacts(Profile(id = "me", displayName = "Ada"), Profile("p", "Deniz"), couple)

    private fun board(
        facts: WidgetFacts,
        at: Instant = now,
    ) = WidgetRules.board(facts, at) as WidgetBoard.Together

    private fun set(
        mine: Int,
        theirs: Int,
        end: Instant = at(17, 3),
    ) = DailySet(
        "s",
        LocalDate.of(2026, 12, 16),
        end,
        List(4) {
            DailyItem("i$it", "s", it, "q$it", "k$it", QuestionKind.Write, "?", emptyList(), it < mine, it < theirs)
        },
    )

    private fun dinner(start: Instant) = NextTogether("e", "Dinner", EventKind.Date, allDay = false, startsAt = start)

    @Test
    fun `nobody signed in, and nobody to be with`() {
        assertEquals(WidgetBoard.SignedOut, WidgetRules.board(WidgetFacts(couple = couple), now))
        assertEquals(WidgetBoard.NotPaired, WidgetRules.board(facts.copy(couple = null), now))
        assertEquals(WidgetBoard.NotPaired, WidgetRules.board(facts.copy(couple = couple.copy(active = false)), now))
        assertNull(WidgetRules.nextChange(WidgetFacts(), now))
    }

    @Test
    fun `the days count in the couple's day`() {
        assertEquals(412L, board(facts).days)
        // 01:00 is still the 16th for a couple whose day starts at 03:00
        assertEquals(412L, board(facts, at(17, 1)).days)
        assertEquals(413L, board(facts, at(17, 3)).days)
        assertNull(board(facts.copy(couple = couple.copy(togetherSince = null))).days)
    }

    @Test
    fun `a feeling and a heart fade by themselves`() {
        val felt =
            facts.copy(feeling = Feeling("tired", now, now.plus(Duration.ofHours(5))), nudgedAt = now)
        assertEquals("tired", board(felt).feeling?.mood)
        assertEquals(now, board(felt).nudgedAt)
        assertEquals(now.plus(Duration.ofHours(3)), WidgetRules.nextChange(felt, now))
        val later = now.plus(Duration.ofHours(3))
        assertNull(board(felt, later).nudgedAt)
        assertEquals(now.plus(Duration.ofHours(5)), WidgetRules.nextChange(felt, later))
        assertNull(board(felt, now.plus(Duration.ofHours(5))).feeling)
    }

    @Test
    fun `the countdown counts days and turns at midnight`() {
        fun countdown(
            start: Instant,
            at: Instant = now,
        ) = board(facts.copy(next = dinner(start)), at).next?.countdown
        assertEquals(WidgetNext.Countdown.Days(3), countdown(at(19, 19)))
        assertEquals(WidgetNext.Countdown.Tomorrow, countdown(at(17, 19)))
        assertEquals(WidgetNext.Countdown.Today, countdown(at(16, 19)))
        assertNull(countdown(at(16, 17)))
        assertEquals(at(17, 0), WidgetRules.nextChange(facts.copy(next = dinner(at(19, 19))), now))
        assertEquals(at(16, 19), WidgetRules.nextChange(facts.copy(next = dinner(at(16, 19))), now))
    }

    @Test
    fun `an all-day event has no time`() {
        val trip = dinner(at(18, 0)).copy(allDay = true)
        val next = board(facts.copy(next = trip)).next!!
        assertNull(next.startsAt)
        assertEquals(LocalDate.of(2026, 12, 18), next.day)
    }

    @Test
    fun `today's questions say who waits for whom`() {
        fun of(
            mine: Int,
            theirs: Int,
        ) = board(facts.copy(questions = set(mine, theirs))).questions
        assertTrue(of(0, 0) is WidgetQuestions.New)
        assertEquals(4, (of(0, 1) as WidgetQuestions.PartnerWaits).left)
        assertEquals(2, (of(2, 1) as WidgetQuestions.Open).left)
        assertEquals(3, (of(1, 0) as WidgetQuestions.Open).left)
        assertEquals(3, (of(1, 4) as WidgetQuestions.PartnerWaits).left)
        assertEquals(2, (of(4, 2) as WidgetQuestions.WaitingForPartner).left)
        assertTrue(of(4, 4) is WidgetQuestions.AllOpen)
    }

    @Test
    fun `yesterday's questions never stand for today`() {
        val old = facts.copy(questions = set(4, 4))
        val questions = board(old, at(17, 3)).questions
        assertTrue(questions is WidgetQuestions.New)
        assertEquals(4, questions.cards.count { !it.mine && !it.theirs })
        assertEquals(at(17, 3), WidgetRules.nextChange(old, now))
    }

    @Test
    fun `premium ends on its day`() {
        val play = facts.copy(couple = couple.copy(premiumSource = PremiumSource.Play, premiumUntil = at(16, 20)))
        assertTrue(board(play).premium)
        assertEquals(false, board(play, at(16, 20)).premium)
        assertEquals(at(16, 20), WidgetRules.nextChange(play, now))
    }
}
