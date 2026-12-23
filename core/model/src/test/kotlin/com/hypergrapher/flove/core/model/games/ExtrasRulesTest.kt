package com.hypergrapher.flove.core.model.games

import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.OpenLinks
import com.hypergrapher.flove.core.model.OpenTarget
import com.hypergrapher.flove.core.model.feed.FeedTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** M16: where a check-in stands, the cups, the bucket list and where the extras' links lead. */
class ExtrasRulesTest {
    private val now: Instant = Instant.parse("2026-12-20T18:00:00Z")

    private fun card(
        key: String,
        kind: String = CheckInQuestion.HEARTS,
        mine: CheckInValue? = null,
        theirs: CheckInValue? = null,
    ) = CheckInCard(key, CheckInQuestion(key, kind, self = key, reveal = key), mine, theirs)

    private val checkIn =
        CheckIn(
            "c1",
            "2026-W51",
            LocalDate.of(2026, 12, 14),
            cards =
                listOf(
                    card("connected"),
                    card("moment", CheckInQuestion.TEXT),
                    card("heard"),
                    card("experiment", CheckInQuestion.EXPERIMENT),
                ),
        )

    private val hearts = CheckInValue(n = 4)

    @Test
    fun aCheckInGoesFromStartToDone() {
        val answered = mapOf("connected" to hearts)
        assertEquals(CheckInStage.Start, CheckInRules.stage(null))
        assertEquals(CheckInStage.Start, CheckInRules.stage(checkIn))
        assertEquals(CheckInStage.Continue, CheckInRules.stage(checkIn, answered))
        assertEquals(CheckInStage.PartnerFirst, CheckInRules.stage(checkIn.copy(partnerDoneAt = now), answered))
        val mine = checkIn.copy(mineDoneAt = now)
        assertEquals(CheckInStage.Waiting, CheckInRules.stage(mine))
        val open = mine.copy(partnerDoneAt = now, open = true)
        assertEquals(CheckInStage.Reveal, CheckInRules.stage(open))
        assertEquals(CheckInStage.Done, CheckInRules.stage(open.copy(revealed = true)))
    }

    @Test
    fun onlyWhatWaitsForMeGoesOnTopOfExplore() {
        val mine = setOf(CheckInStage.Continue, CheckInStage.PartnerFirst, CheckInStage.Reveal)
        CheckInStage.entries.forEach { assertEquals(it.name, it in mine, CheckInRules.needsMe(it)) }
    }

    @Test
    fun lastWeekStaysUntilItWasOpened() {
        val last = checkIn.copy(id = "c0", mineDoneAt = now, partnerDoneAt = now, open = true)
        assertEquals("c0", CheckInRules.current(ExtrasState(checkin = checkIn, lastCheckin = last))?.id)
        val seen = last.copy(revealed = true)
        assertEquals("c1", CheckInRules.current(ExtrasState(checkin = checkIn, lastCheckin = seen))?.id)
        assertNull(CheckInRules.current(ExtrasState(lastCheckin = seen)))
    }

    @Test
    fun thePhonesAnswersWinOverTheServersAlsoWhenTakenBack() {
        val stored = checkIn.copy(cards = checkIn.cards.map { it.copy(mine = CheckInValue(n = 1)) })
        val answers = CheckInRules.answers(stored, mapOf("connected" to hearts, "moment" to null))
        assertEquals(hearts, answers["connected"])
        assertFalse("moment" in answers)
        assertEquals(1, answers["heard"]?.n)
    }

    @Test
    fun wordsMayStayEmptyHeartsAndTheExperimentMayNot() {
        assertEquals(
            listOf(false, true, false, false),
            checkIn.cards.map { it.question.optional },
        )
    }

    @Test
    fun theHeadlineIsOnlyWarmWhenBothFeltClose() {
        fun closeness(
            mine: Int?,
            theirs: Int?,
        ) = CheckInRules.closeness(
            checkIn.copy(
                cards = listOf(card("connected", mine = CheckInValue(n = mine), theirs = CheckInValue(n = theirs))),
            ),
        )
        assertEquals(CheckInRules.Closeness.BothClose, closeness(4, 5))
        assertEquals(CheckInRules.Closeness.Open, closeness(5, 3))
        assertEquals(CheckInRules.Closeness.Open, closeness(2, 5))
        assertEquals(CheckInRules.Closeness.BothFar, closeness(2, 1))
        assertEquals(CheckInRules.Closeness.Open, closeness(5, null))
    }

    private val ways = listOf("a", "b", "c", "d").map { CupWay(it, "heart", it, "") }

    @Test
    fun aTieGoesToTheEarlierWayAndZeroIsNeverOnTop() {
        assertEquals(listOf("b", "a", "c"), CupRules.top3(ways, mapOf("a" to 3, "b" to 5, "c" to 3, "d" to 3)))
        assertEquals(listOf("d"), CupRules.top3(ways, mapOf("a" to 0, "b" to 0, "c" to 0, "d" to 1)))
    }

    @Test
    fun theSharedWaysAreMineFirst() {
        val shared = CupRules.shared(CupResult(top3 = listOf("a", "b", "c")), CupResult(top3 = listOf("c", "a", "d")))
        assertEquals(listOf("a", "c"), shared)
    }

    @Test
    fun aCupIsAsFullAsItsHearts() {
        assertEquals(0f, CupRules.fill(CupResult()), 0f)
        assertEquals(1f, CupRules.fill(CupResult(mapOf("a" to 5, "b" to 5))), 0f)
        assertEquals(0.5f, CupRules.fill(CupResult(mapOf("a" to 5, "b" to 0))), 0f)
    }

    private val items =
        listOf(
            BucketItem("old", "Old", createdAt = now.minusSeconds(100)),
            BucketItem("new", "New", BucketItem.WISH_LIST, "k1", createdAt = now),
            BucketItem("done", "Done", BucketItem.DATE_IDEA, "k2", createdAt = now, doneAt = now),
        )

    @Test
    fun theBucketListShowsWhatIsLeftFirst() {
        fun ids(filter: BucketFilter) = BucketRules.list(items, filter).map { it.id }
        assertEquals(listOf("new", "old", "done"), ids(BucketFilter.All))
        assertEquals(listOf("new", "old"), ids(BucketFilter.ToDo))
        assertEquals(listOf("done"), ids(BucketFilter.Done))
    }

    @Test
    fun aWishKnowsWhereItStands() {
        val state = ExtrasState(bucket = items, plans = listOf(PlannedThing("Ferry", now)))

        fun state(
            source: String,
            key: String?,
            title: String,
        ) = BucketRules.wishState(state, BucketWish(title, source, key))
        assertEquals(WishState.OnList, state(BucketItem.WISH_LIST, "k1", "New"))
        assertEquals(WishState.Open, state(BucketItem.DATE_IDEA, "k1", "New"))
        assertEquals(WishState.Done, state(BucketItem.DATE_IDEA, "k2", "Done"))
        assertEquals(WishState.Planned, state(BucketItem.DATE_IDEA, "k3", "ferry"))
        assertEquals(WishState.Open, state(BucketItem.WISH_LIST, null, "Other"))
        assertEquals(WishState.Open, BucketRules.wishState(null, BucketWish("New", BucketItem.WISH_LIST, "k1")))
    }

    @Test
    fun theLinksOfTheExtrasOpenTheirScreens() {
        assertEquals(OpenTarget.CheckIn(), OpenLinks.parse("flove://open/checkin"))
        assertEquals(OpenTarget.CheckIn("c1", "k2"), OpenLinks.parse("flove://open/checkin/c1/k2"))
        assertEquals(OpenTarget.DateIdeas, OpenLinks.parse("flove://open/dates"))
        assertEquals(OpenTarget.BucketList, OpenLinks.parse("flove://open/bucket"))
    }

    @Test
    fun theFeedRowsOfTheExtrasOpenTheirScreens() {
        fun target(
            type: String,
            subjectType: String? = null,
        ) = FeedTargets.of(
            FeedEvent("e", "c", "partner", type, subjectType, "s1", LocalDate.ofEpochDay(0), "{}", false, now),
        )
        assertEquals(OpenTarget.CheckIn("s1"), target("checkin_done"))
        assertEquals(OpenTarget.DateIdeas, target("date_idea_match"))
        assertEquals(OpenTarget.BucketList, target("bucket_item_done"))
        assertTrue(target("thread_message", "checkin") is OpenTarget.CheckIn)
    }

    // review M16 H1
    @Test
    fun lastWeeksCheckInComesFirstWhileItCanStillBeFinished() {
        val late = checkIn.copy(id = "c0", partnerDoneAt = now, lateUntil = now.plusSeconds(60))

        fun current(
            late: CheckIn?,
            thisWeek: CheckIn? = null,
        ) = CheckInRules.current(ExtrasState(checkin = thisWeek, lateCheckin = late))?.id
        assertEquals("c0", current(late))
        assertEquals("c0", current(late, checkIn))
        assertEquals(CheckInStage.PartnerFirst, CheckInRules.stage(late))
        // I finished it: it waits, until one of us did this week's
        val mine = late.copy(mineDoneAt = now, partnerDoneAt = null)
        assertEquals("c0", current(mine))
        assertEquals("c0", current(mine, checkIn))
        assertEquals("c1", current(mine, checkIn.copy(partnerDoneAt = now)))
        assertEquals("c1", current(null, checkIn))
    }

    // review M16 M1
    @Test
    fun theFirstQuestionThatNeedsAnAnswerIsFound() {
        assertEquals("connected", CheckInRules.firstMissing(checkIn, emptyMap()))
        val hearts = mapOf("connected" to hearts, "heard" to hearts)
        assertEquals("experiment", CheckInRules.firstMissing(checkIn, hearts))
        assertNull(
            CheckInRules.firstMissing(checkIn, hearts + ("experiment" to CheckInValue(tried = CheckInValue.YES))),
        )
    }

    // review M16 M4
    @Test
    fun aFewMatchesAreAMomentAndTheRestAreInTheList() {
        val matches = (1..6).map { DateIdea("i$it", "i$it", "", "", at = now.plusSeconds(it.toLong())) }
        assertEquals("i6", MatchRules.unseen(matches, emptySet()).first().id)
        val after = MatchRules.seenAfter(matches, emptySet(), "i6")
        assertEquals(listOf("i5", "i4"), MatchRules.unseen(matches, after).map { it.id })
        assertEquals(setOf("i1"), MatchRules.firstSeen(matches.take(2), now.plusSeconds(86_401)))
    }
}
