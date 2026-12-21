package com.hypergrapher.flove.core.model.letters

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class LetterCountdownsTest {
    private val now = Instant.parse("2026-12-21T10:00:00Z")

    @Test
    fun tenMinutesAheadReadsTenMinutes() {
        assertEquals(Countdown.Minutes(10), LetterCountdowns.of(now.plusSeconds(600), now))
    }

    @Test
    fun aSecondLeftIsNow() {
        assertEquals(Countdown.Now, LetterCountdowns.of(now.plusSeconds(1), now))
    }

    @Test
    fun aTimePastIsNow() {
        assertEquals(Countdown.Now, LetterCountdowns.of(now.minus(Duration.ofDays(1)), now))
    }

    @Test
    fun partialMinutesRoundUp() {
        assertEquals(Countdown.Minutes(4), LetterCountdowns.of(now.plusSeconds(181), now))
    }

    @Test
    fun fiftyNineMinutesNeverReadsSixty() {
        assertEquals(Countdown.Minutes(59), LetterCountdowns.of(now.plusSeconds(3599), now))
    }

    @Test
    fun hoursAndMinutes() {
        assertEquals(Countdown.Hours(hours = 7, minutes = 30), LetterCountdowns.of(now.plusSeconds(27_000), now))
    }

    @Test
    fun daysAndHours() {
        val days = Duration.ofDays(318).plusHours(7)
        assertEquals(Countdown.Days(days = 318, hours = 7), LetterCountdowns.of(now.plus(days), now))
    }
}

class LetterRulesTest {
    private val now = Instant.parse("2026-12-21T10:00:00Z")

    private fun problems(
        title: String = "Open when",
        body: String = "Hello",
        occasion: LetterOccasion = LetterOccasion.CantSleep,
        openAt: Instant? = null,
        hasPhoto: Boolean = false,
        premium: Boolean = false,
    ) = LetterRules.problems(title, body, occasion, openAt, now, hasPhoto, premium)

    @Test
    fun aMoodLetterWithTextCanBeSealed() {
        assertEquals(emptySet<LetterProblem>(), problems())
    }

    @Test
    fun blankTitleAndBodyAreNamed() {
        assertEquals(setOf(LetterProblem.TitleEmpty, LetterProblem.BodyEmpty), problems(title = "  ", body = "\n"))
    }

    @Test
    fun lengthsCountCodePoints() {
        val title = "a".repeat(LETTER_TITLE_MAX)
        assertEquals(emptySet<LetterProblem>(), problems(title = title))
        assertEquals(setOf(LetterProblem.TitleTooLong), problems(title = title + "b"))
        // An emoji is one character for the server, two UTF-16 units for Kotlin.
        val emoji = "\uD83D\uDE00".repeat(LETTER_TITLE_MAX)
        assertEquals(emptySet<LetterProblem>(), problems(title = emoji))
        assertEquals(setOf(LetterProblem.BodyTooLong), problems(body = "a".repeat(LETTER_BODY_MAX + 1)))
    }

    @Test
    fun dateLettersNeedAFutureTime() {
        assertEquals(setOf(LetterProblem.DateMissing), problems(occasion = LetterOccasion.Date, openAt = null))
        assertEquals(
            setOf(LetterProblem.DateInPast),
            problems(occasion = LetterOccasion.Anniversary, openAt = now.minusSeconds(5)),
        )
        assertEquals(emptySet<LetterProblem>(), problems(occasion = LetterOccasion.Date, openAt = now.plusSeconds(600)))
    }

    @Test
    fun anytimeIgnoresTheDate() {
        assertEquals(emptySet<LetterProblem>(), problems(occasion = LetterOccasion.Anytime, openAt = null))
    }

    @Test
    fun photosNeedPremium() {
        assertEquals(setOf(LetterProblem.PhotoNeedsPremium), problems(hasPhoto = true, premium = false))
        assertEquals(emptySet<LetterProblem>(), problems(hasPhoto = true, premium = true))
    }

    @Test
    fun freeCouplesKeepThreeWaitingLetters() {
        assertEquals(FREE_SEALED_LETTER_LIMIT, LetterRules.sealedLimit(premium = false))
        assertNull(LetterRules.sealedLimit(premium = true))
    }
}

class LetterSectionsTest {
    private val me = "ada"
    private val partner = "ben"
    private val t0 = Instant.parse("2026-12-20T10:00:00Z")

    private fun letter(
        id: String,
        from: String,
        to: String,
        status: LetterStatus,
        createdMinutes: Long = 0,
        openAt: Instant? = null,
        openedAt: Instant? = null,
        deliveredAt: Instant? = null,
    ) = Letter(
        id = id,
        fromUser = from,
        toUser = to,
        title = "t$id",
        occasion = LetterOccasion.Anytime,
        trigger = LetterTrigger.Anytime,
        openAt = openAt,
        triggerMoods = emptyList(),
        status = status,
        sealedAt = t0,
        deliveredAt = deliveredAt,
        openedAt = openedAt,
        createdAt = t0.plusSeconds(createdMinutes * 60),
    )

    @Test
    fun forYouHidesDraftsAndSortsReadyWaitingOpened() {
        val letters =
            listOf(
                letter("opened", partner, me, LetterStatus.Opened, openedAt = t0.plusSeconds(900)),
                letter("waiting-late", partner, me, LetterStatus.Sealed, openAt = t0.plusSeconds(7200)),
                letter("ready", partner, me, LetterStatus.Delivered, deliveredAt = t0),
                letter("waiting-soon", partner, me, LetterStatus.Sealed, openAt = t0.plusSeconds(600)),
                letter("draft", partner, me, LetterStatus.Draft),
                letter("mine", me, partner, LetterStatus.Sealed),
            )
        assertEquals(
            listOf("ready", "waiting-soon", "waiting-late", "opened"),
            LetterSections.forYou(letters, me).map { it.id },
        )
    }

    @Test
    fun fromYouShowsDraftsFirstThenNewest() {
        val letters =
            listOf(
                letter("old", me, partner, LetterStatus.Opened, createdMinutes = 1),
                letter("new", me, partner, LetterStatus.Sealed, createdMinutes = 5),
                letter("draft", me, partner, LetterStatus.Draft, createdMinutes = 2),
                letter("theirs", partner, me, LetterStatus.Delivered),
            )
        assertEquals(listOf("draft", "new", "old"), LetterSections.fromYou(letters, me).map { it.id })
    }

    @Test
    fun cardStateIsSeenFromTheViewer() {
        // H4: the same delivered letter is ready for the receiver and only "delivered" for the sender
        fun state(
            status: LetterStatus,
            from: String,
            to: String,
            viewer: String,
        ) = letter("x", from, to, status).cardState(viewer)
        assertEquals(LetterCardState.Draft, state(LetterStatus.Draft, me, partner, me))
        assertEquals(LetterCardState.Waiting, state(LetterStatus.Sealed, me, partner, me))
        assertEquals(LetterCardState.Waiting, state(LetterStatus.Sealed, partner, me, me))
        assertEquals(LetterCardState.Ready, state(LetterStatus.Delivered, partner, me, me))
        assertEquals(LetterCardState.Delivered, state(LetterStatus.Delivered, me, partner, me))
        assertEquals(LetterCardState.Opened, state(LetterStatus.Opened, me, partner, me))
        assertEquals(LetterCardState.Opened, state(LetterStatus.Opened, partner, me, me))
    }

    @Test
    fun aDueDateLetterToMeIsReadableBeforeTheJobHasDeliveredIt() {
        // L1: the server delivers a due date letter when it is opened
        val now = t0.plusSeconds(3600)
        val due =
            letter(
                "x",
                partner,
                me,
                LetterStatus.Sealed,
            ).copy(trigger = LetterTrigger.Date, openAt = now.minusSeconds(60))
        val later = due.copy(openAt = now.plusSeconds(60))
        assertTrue(due.readableBy(me, now))
        assertFalse(later.readableBy(me, now))
        assertFalse(due.readableBy(partner, now))
        // the list shows such a letter as ready, for the receiver only
        assertEquals(LetterCardState.Ready, due.cardState(me, now))
        assertEquals(LetterCardState.Waiting, due.cardState(me, now.minusSeconds(3600)))
        assertEquals(LetterCardState.Waiting, due.copy(fromUser = me, toUser = partner).cardState(me, now))
        assertTrue(letter("y", partner, me, LetterStatus.Delivered).readableBy(me, now))
        assertFalse(letter("y", partner, me, LetterStatus.Sealed).readableBy(me, now))
    }

    @Test
    fun unknownStatusStaysSealed() {
        assertEquals(LetterStatus.Sealed, LetterStatus.fromKey("something_new"))
        assertEquals(LetterOccasion.FeelSad, LetterOccasion.fromKey("feel_sad"))
        assertNull(LetterOccasion.fromKey("nope"))
    }
}
