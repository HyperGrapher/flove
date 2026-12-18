package com.hypergrapher.flove.core.model.rituals

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class RitualsTest {
    private val day = LocalDate.of(2026, 12, 18)
    private val mine = MyRating(rating = 3, line = "Quiet walk", mood = "tired")
    private val theirs = PartnerRating(rating = 5, line = "Dinner was great")

    private fun state(
        myRating: MyRating? = null,
        partnerRated: Boolean = false,
        partnerRating: PartnerRating? = null,
    ) = TonightState(
        day = day,
        myRating = myRating,
        partnerRated = partnerRated,
        partnerRatedAt = if (partnerRated) Instant.parse("2026-12-18T20:41:00Z") else null,
        partnerRating = partnerRating,
        myMood = null,
        partnerMood = null,
    )

    @Test
    fun nobodyRatedIsNotRated() {
        assertEquals(TonightStatus.NotRated, state().status)
        assertFalse(state().revealed)
    }

    @Test
    fun partnerRatingFirstShowsPartnerRatedFirstAndHidesTheRating() {
        val s = state(partnerRated = true, partnerRating = null)
        assertEquals(TonightStatus.PartnerRatedFirst, s.status)
        assertFalse(s.revealed)
    }

    @Test
    fun myRatingAloneIsWaitingForThePartnerAndKeepsTheirRatingHidden() {
        val s = state(myRating = mine)
        assertEquals(TonightStatus.WaitingForPartner, s.status)
        assertFalse(s.revealed)
    }

    @Test
    fun bothRatedRevealsBothSides() {
        val s = state(myRating = mine, partnerRated = true, partnerRating = theirs)
        assertEquals(TonightStatus.BothDone, s.status)
        assertTrue(s.revealed)
    }

    @Test
    fun nudgeRefusalsMapToTheirServerKinds() {
        assertEquals(NudgeRefusal.TooSoon, NudgeRefusal.fromKind("nudge_pace"))
        assertEquals(NudgeRefusal.DailyLimit, NudgeRefusal.fromKind("nudges"))
        assertNull(NudgeRefusal.fromKind("appreciations"))
    }

    @Test
    fun enumNamesBecomeTheStoredMoodKeys() {
        assertEquals("happy", MoodKeys.fromEnumName("Happy"))
        assertEquals("miss_you", MoodKeys.fromEnumName("MissYou"))
        assertEquals("cant_sleep", MoodKeys.fromEnumName("CantSleep"))
        assertEquals("need_boost", MoodKeys.fromEnumName("NeedBoost"))
        assertEquals(12, MoodKeys.all.size)
    }
}
