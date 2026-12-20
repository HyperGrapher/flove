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
    private val mine = MyRating(rating = 3, line = "Quiet walk")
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

    // review 2026-12-19: a feeling counts until the server's expiry (12 hours or the couple day's end)
    private val shared = java.time.Instant.parse("2026-12-18T20:00:00Z")

    @Test
    fun aFeelingIsActiveUntilItExpires() {
        val feeling = Feeling("tired", shared, shared.plusSeconds(7 * 3600))
        val state = FeelingsState(partner = feeling)
        assertEquals(feeling, state.activeAt(shared.plusSeconds(7 * 3600 - 1)).partner)
        assertEquals(null, state.activeAt(shared.plusSeconds(7 * 3600)).partner)
    }

    @Test
    fun theNextExpiryIsTheEarliestStillActive() {
        val early = Feeling("calm", shared, shared.plusSeconds(3600))
        val late = Feeling("tired", shared, shared.plusSeconds(12 * 3600))
        val state = FeelingsState(mine = late, partner = early)
        assertEquals(early.expiresAt, state.nextExpiry(shared))
        assertEquals(late.expiresAt, state.nextExpiry(shared.plusSeconds(3601)))
        assertEquals(null, state.nextExpiry(shared.plusSeconds(12 * 3600)))
        assertEquals(null, FeelingsState().nextExpiry(shared))
    }
}
