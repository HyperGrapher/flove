package com.hypergrapher.flove.core.model.feed

import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.OpenLinks
import com.hypergrapher.flove.core.model.OpenTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class FeedLogicTest {
    private val me = "me"
    private val partner = "partner"
    private val today = LocalDate.of(2026, 12, 17)
    private val noon = Instant.parse("2026-12-17T12:00:00Z")

    private fun event(
        id: String,
        type: String,
        actor: String? = partner,
        subjectType: String? = null,
        subjectId: String? = null,
        payload: String = "{}",
        day: LocalDate = today,
        at: Instant = noon,
    ) = FeedEvent(
        id = id,
        coupleId = "couple",
        actorId = actor,
        type = type,
        subjectType = subjectType,
        subjectId = subjectId,
        day = day,
        payloadJson = payload,
        silent = false,
        createdAt = at,
    )

    private fun answered(
        id: String,
        set: String = "set-1",
        key: String = "q.en.dream_trip",
        actor: String? = partner,
        day: LocalDate = today,
        at: Instant = noon,
    ) = event(
        id,
        FeedTypes.QUESTION_ANSWERED,
        actor,
        "question",
        "item-$id",
        """{"set_id":"$set","question_key":"$key","kind":"guess"}""",
        day = day,
        at = at,
    )

    private fun context(
        read: Set<String> = emptySet(),
        answers: Set<AnsweredQuestion> = emptySet(),
        open: Set<String> = setOf("item-e1", "item-e2", "item-a", "item-b", "item-q", "item-theirs"),
    ) = FeedContext(me = me, readEventIds = read, myAnswers = answers, today = today, openItemIds = open)

    @Test
    fun partnersAnswerIsNeedsYouUntilIAnswerThatQuestion() {
        val event = answered("e1")
        assertTrue(NeedsYouRules.needsYou(event, context()))
        assertFalse(
            NeedsYouRules.needsYou(event, context(answers = setOf(AnsweredQuestion("set-1", "q.en.dream_trip")))),
        )
        // a different question of the same set still needs me
        assertTrue(NeedsYouRules.needsYou(event, context(answers = setOf(AnsweredQuestion("set-1", "q.en.other")))))
    }

    @Test
    fun myOwnAnswersAreNeverNeedsYouOrUnread() {
        val mine = answered("e2", actor = me)
        assertFalse(NeedsYouRules.needsYou(mine, context()))
        assertFalse(NeedsYouRules.unread(mine, context()))
    }

    // review M09 M4: the appreciation text and its hearted state; the mood key of a mood event
    @Test
    fun appreciationCarriesItsTextAndKnowsWhenItWasHearted() {
        val sent =
            event(
                "a1",
                FeedTypes.APPRECIATION_SENT,
                subjectType = "appreciation",
                subjectId = "ap",
                payload = """{"body":"Thanks"}""",
            )
        val old = event("a0", FeedTypes.APPRECIATION_SENT, subjectType = "appreciation", subjectId = "ap0")
        val heart =
            event("h1", FeedTypes.APPRECIATION_HEARTED, actor = me, subjectType = "appreciation", subjectId = "ap")
        val mood = event("m1", FeedTypes.MOOD_SET, payload = """{"mood":"miss_you"}""")
        val items = FeedBuilder.items(listOf(sent, old, heart, mood), context()).associateBy { it.event.id }
        assertEquals("Thanks", items.getValue("a1").body)
        assertTrue(items.getValue("a1").hearted)
        assertNull(items.getValue("a0").body)
        assertFalse(items.getValue("a0").hearted)
        assertEquals("miss_you", items.getValue("m1").mood)
    }

    // review 2026-12-19: a feeling question is Needs you until I share a feeling, and for 12 hours at most
    @Test
    fun aFeelingQuestionIsNeedsYouUntilIShareOrTwelveHoursPass() {
        val asked = event("f1", FeedTypes.FEELING_ASKED)
        val soon = noon.plusSeconds(3600)
        val ctx = context().copy(now = soon)
        assertTrue(FeedBuilder.items(listOf(asked), ctx).single().needsYou)
        // I shared a feeling after the question
        val shared =
            event("f2", FeedTypes.MOOD_SET, actor = me, payload = """{"mood":"calm"}""", at = noon.plusSeconds(600))
        assertFalse(FeedBuilder.items(listOf(shared, asked), ctx).first { it.event.id == "f1" }.needsYou)
        // I shared one before the question: still open
        val earlier =
            event("f3", FeedTypes.MOOD_SET, actor = me, payload = """{"mood":"calm"}""", at = noon.minusSeconds(600))
        assertTrue(FeedBuilder.items(listOf(asked, earlier), ctx).first { it.event.id == "f1" }.needsYou)
        // 13 hours later it is no longer waiting
        assertFalse(
            FeedBuilder.items(listOf(asked), context().copy(now = noon.plusSeconds(13 * 3600))).single().needsYou,
        )
        // my own question never needs me
        assertFalse(FeedBuilder.items(listOf(event("f4", FeedTypes.FEELING_ASKED, actor = me)), ctx).single().needsYou)
    }

    @Test
    fun aFeelingQuestionOpensTheFeelingSheet() {
        assertEquals(OpenTarget.Feeling, FeedTargets.of(event("f1", FeedTypes.FEELING_ASKED)))
        assertEquals(OpenTarget.Feeling, OpenLinks.parse("flove://open/feeling"))
    }

    @Test
    fun answerPayloadWithoutTheKeysIsNotNeedsYou() {
        val broken = event("e3", FeedTypes.QUESTION_ANSWERED, subjectType = "question", payload = "{}")
        assertFalse(NeedsYouRules.needsYou(broken, context()))
        assertNull(NeedsYouRules.questionOf(broken))
        assertNull(NeedsYouRules.questionOf(event("e4", FeedTypes.QUESTION_ANSWERED, payload = "not json")))
    }

    @Test
    fun unreadThreadMessageIsNeedsYouUntilRead() {
        val message = event("t1", FeedTypes.THREAD_MESSAGE, subjectType = "question", subjectId = "item-1")
        assertTrue(NeedsYouRules.needsYou(message, context()))
        assertTrue(NeedsYouRules.unread(message, context()))
        assertFalse(NeedsYouRules.needsYou(message, context(read = setOf("t1"))))
        assertFalse(NeedsYouRules.unread(message, context(read = setOf("t1"))))
    }

    @Test
    fun otherTypesAreNeverNeedsYou() {
        listOf(
            FeedTypes.PAIRED,
            FeedTypes.QUESTIONS_COMPLETED,
            FeedTypes.MOOD_SET,
            FeedTypes.NUDGE_SENT,
        ).forEach { type ->
            assertFalse(type, NeedsYouRules.needsYou(event("x", type), context()))
        }
    }

    @Test
    fun needsYouCountIgnoresFiltersAndMyOwnItems() {
        val items =
            FeedBuilder.items(
                listOf(
                    answered("a"),
                    answered("b", key = "q.en.2"),
                    answered("mine", actor = me),
                    event("p", FeedTypes.PAIRED),
                ),
                context(),
            )
        assertEquals(2, FeedBuilder.needsYouCount(items))
        // the partner's pairing event is unread too: unread is not limited to the two answers
        assertEquals(3, FeedBuilder.unreadCount(items))
    }

    @Test
    fun filtersHideMyEventsUnlessIncludeMineIsOn() {
        val items = FeedBuilder.items(listOf(answered("theirs"), answered("mine", actor = me)), context())
        val hidden = FeedBuilder.filter(items, FeedFilters(), me, today).map { it.event.id }
        val shown = FeedBuilder.filter(items, FeedFilters(includeMine = true), me, today).map { it.event.id }
        assertEquals(listOf("theirs"), hidden)
        assertEquals(listOf("theirs", "mine"), shown)
    }

    @Test
    fun chipsAndCategoriesCombine() {
        val message = event("t", FeedTypes.THREAD_MESSAGE, subjectType = "ritual", subjectId = "r")
        val items =
            FeedBuilder.items(
                listOf(answered("q"), message, event("p", FeedTypes.PAIRED)),
                context(read = setOf("t")),
            )
        val needs = FeedBuilder.filter(items, FeedFilters(chip = FeedChip.NeedsYou), me, today)
        assertEquals(listOf("q"), needs.map { it.event.id })
        val rituals =
            FeedBuilder.filter(
                items,
                FeedFilters(activities = setOf(ActivityType.Ritual), includeMine = true),
                me,
                today,
            )
        assertEquals(listOf("t"), rituals.map { it.event.id })
        val unread = FeedBuilder.filter(items, FeedFilters(chip = FeedChip.Unread), me, today)
        assertEquals(listOf("q", "p"), unread.map { it.event.id })
    }

    @Test
    fun timeRangesUseTheCouplesToday() {
        assertTrue(FeedBuilder.inRange(today, FeedRange.Today, today))
        assertFalse(FeedBuilder.inRange(today.minusDays(1), FeedRange.Today, today))
        assertTrue(FeedBuilder.inRange(today.minusDays(6), FeedRange.ThisWeek, today))
        assertFalse(FeedBuilder.inRange(today.minusDays(7), FeedRange.ThisWeek, today))
        assertTrue(FeedBuilder.inRange(today.minusMonths(1), FeedRange.ThisMonth, today))
        assertFalse(FeedBuilder.inRange(today.minusMonths(1).minusDays(1), FeedRange.ThisMonth, today))
        assertTrue(FeedBuilder.inRange(LocalDate.of(2000, 1, 1), FeedRange.All, today))
    }

    @Test
    fun activitiesFollowTheSubjectOfThreadMessages() {
        assertEquals(ActivityType.Question, FeedActivity.of(FeedTypes.QUESTION_ANSWERED, "question"))
        assertEquals(ActivityType.Memory, FeedActivity.of(FeedTypes.THREAD_MESSAGE, "memory"))
        assertEquals(ActivityType.Game, FeedActivity.of(FeedTypes.THREAD_MESSAGE, "game"))
        assertEquals(ActivityType.Nudge, FeedActivity.of("future_type", null))
    }

    @Test
    fun rowsCollapseThreadMessagesOfOneSubjectWithinHalfAnHour() {
        val base = noon
        val items =
            FeedBuilder.items(
                listOf(
                    event(
                        "m3",
                        FeedTypes.THREAD_MESSAGE,
                        subjectType = "question",
                        subjectId = "s1",
                        at = base.plusSeconds(600),
                    ),
                    event(
                        "m2",
                        FeedTypes.THREAD_MESSAGE,
                        subjectType = "question",
                        subjectId = "s1",
                        at = base.plusSeconds(300),
                    ),
                    event("m1", FeedTypes.THREAD_MESSAGE, subjectType = "question", subjectId = "s1", at = base),
                    event("other", FeedTypes.THREAD_MESSAGE, subjectType = "question", subjectId = "s2", at = base),
                ),
                context(read = setOf("m1", "m2", "m3", "other")),
            )
        val rows = FeedBuilder.rows(items)
        assertEquals(2, rows.size)
        val run = rows[0] as FeedRow.ThreadRun
        assertEquals(3, run.items.size)
        assertEquals("s1", run.subjectId)
        assertTrue(rows[1] is FeedRow.Single)
    }

    @Test
    fun aGapOverHalfAnHourStartsANewRow() {
        val items =
            FeedBuilder.items(
                listOf(
                    event(
                        "late",
                        FeedTypes.THREAD_MESSAGE,
                        subjectType = "question",
                        subjectId = "s1",
                        at = noon.plusSeconds(3600),
                    ),
                    event("early", FeedTypes.THREAD_MESSAGE, subjectType = "question", subjectId = "s1", at = noon),
                ),
                context(),
            )
        assertEquals(2, FeedBuilder.rows(items).size)
    }

    @Test
    fun aSingleThreadMessageIsASingleRow() {
        val items =
            FeedBuilder.items(
                listOf(event("only", FeedTypes.THREAD_MESSAGE, subjectType = "question", subjectId = "s1")),
                context(),
            )
        assertTrue(FeedBuilder.rows(items).single() is FeedRow.Single)
    }

    @Test
    fun rowsGroupByCoupleDayNewestFirst() {
        val yesterday = today.minusDays(1)
        val items =
            FeedBuilder.items(
                listOf(
                    answered("today-1", at = noon.plusSeconds(60)),
                    answered("today-2", key = "q.en.2", at = noon),
                    answered("yesterday", day = yesterday, at = noon.minusSeconds(86400)),
                ),
                context(),
            )
        val sections = FeedBuilder.days(FeedBuilder.rows(items))
        assertEquals(listOf(today, yesterday), sections.map { it.day })
        assertEquals(2, sections[0].rows.size)
        assertEquals(1, sections[1].rows.size)
    }

    @Test
    fun threadMessagesDoNotCollapseAcrossDays() {
        val items =
            FeedBuilder.items(
                listOf(
                    event(
                        "new",
                        FeedTypes.THREAD_MESSAGE,
                        subjectType = "question",
                        subjectId = "s1",
                        at = noon.plusSeconds(60),
                    ),
                    event(
                        "old",
                        FeedTypes.THREAD_MESSAGE,
                        subjectType = "question",
                        subjectId = "s1",
                        day = today.minusDays(1),
                        at = noon,
                    ),
                ),
                context(),
            )
        assertEquals(2, FeedBuilder.rows(items).size)
    }

    @Test
    fun aRowKeyIsStableForItsFirstEvent() {
        val items = FeedBuilder.items(listOf(answered("first")), context())
        assertEquals("first", FeedBuilder.rows(items).single().key)
    }

    @Test
    fun rowsOpenTheQuestionTheyAreAbout() {
        assertEquals(OpenTarget.Question("item-a"), FeedTargets.of(answered("a")))
        assertEquals(
            OpenTarget.Question("item-2"),
            FeedTargets.of(event("t", FeedTypes.THREAD_MESSAGE, subjectType = "question", subjectId = "item-2")),
        )
    }

    @Test
    fun otherRowsOpenTheirListOrHome() {
        assertEquals(OpenTarget.Questions, FeedTargets.of(event("c", FeedTypes.QUESTIONS_COMPLETED)))
        assertEquals(OpenTarget.Home, FeedTargets.of(event("p", FeedTypes.PAIRED)))
        assertEquals(
            OpenTarget.Home,
            FeedTargets.of(event("m", FeedTypes.THREAD_MESSAGE, subjectType = "memory", subjectId = "x")),
        )
        assertEquals(OpenTarget.Home, FeedTargets.of(event("q", FeedTypes.QUESTION_ANSWERED, subjectId = null)))
    }

    @Test
    fun aNewExperimentOpensItsRoundAndAsksNothing() {
        val row =
            event(
                "x",
                FeedTypes.GAME_EXPERIMENT_SET,
                subjectType = "game",
                subjectId = "round-1",
                payload = """{"area_title":"Time just for us"}""",
            )
        assertEquals(OpenTarget.Round("round-1"), FeedTargets.of(row))
        assertEquals("Time just for us", NeedsYouRules.payloadField(row, "area_title"))
        assertFalse(NeedsYouRules.needsYou(row, context()))
    }

    @Test
    fun filtersSurviveAStoredRoundTrip() {
        val filters =
            FeedFilters(
                chip = FeedChip.Unread,
                includeMine = true,
                activities = setOf(ActivityType.Memory),
                range = FeedRange.ThisWeek,
            )
        assertEquals(filters, FeedFilterCodec.decode(FeedFilterCodec.encode(filters)))
    }

    @Test
    fun aMissingOrDamagedStoredFilterReadsAsTheDefaults() {
        assertEquals(FeedFilters(), FeedFilterCodec.decode(null))
        assertEquals(FeedFilters(), FeedFilterCodec.decode("not json"))
    }

    @Test
    fun clearingKeepsTheChipAndIncludeMine() {
        val cleared =
            FeedFilters(
                chip = FeedChip.NeedsYou,
                includeMine = true,
                activities = setOf(ActivityType.Game),
                range = FeedRange.Today,
            ).cleared()
        assertEquals(FeedFilters(chip = FeedChip.NeedsYou, includeMine = true), cleared)
        assertFalse(cleared.isActive)
    }

    @Test
    fun theDayOfAListPositionCountsTheDividersToo() {
        val yesterday = today.minusDays(1)
        val items =
            FeedBuilder.items(
                listOf(
                    answered("t1", at = noon.plusSeconds(60)),
                    answered("t2", key = "q.en.2", at = noon),
                    answered("y1", day = yesterday, at = noon.minusSeconds(86400)),
                ),
                context(),
            )
        val sections = FeedBuilder.days(FeedBuilder.rows(items))
        // list: [divider today, t1, t2, divider yesterday, y1]
        assertEquals(today, FeedBuilder.dayAtListIndex(sections, 0))
        assertEquals(today, FeedBuilder.dayAtListIndex(sections, 2))
        assertEquals(yesterday, FeedBuilder.dayAtListIndex(sections, 3))
        assertEquals(yesterday, FeedBuilder.dayAtListIndex(sections, 4))
        assertEquals(yesterday, FeedBuilder.dayAtListIndex(sections, 99))
        assertNull(FeedBuilder.dayAtListIndex(emptyList(), 0))
    }

    // Review M08 H1: silent events (new_day) are never rows, unread or counted.
    @Test
    fun h1SilentEventsNeverBecomeRowsOrUnread() {
        val silent = event("n1", FeedTypes.NEW_DAY, actor = null).copy(silent = true)
        assertFalse(NeedsYouRules.unread(silent, context()))
        val items = FeedBuilder.items(listOf(silent, answered("e1")), context())
        assertEquals(listOf("e1"), items.map { it.event.id })
        assertEquals(1, FeedBuilder.unreadCount(items))
        assertEquals(1, FeedBuilder.needsYouCount(items))
    }

    @Test
    fun myOwnArrivalIsNoRowForMe() {
        val mine = event("p1", FeedTypes.PLACE_EVENTS.first(), actor = me)
        val theirs = event("p2", FeedTypes.PLACE_EVENTS.first(), actor = partner)
        assertEquals(listOf("p2"), FeedBuilder.items(listOf(mine, theirs), context()).map { it.event.id })
    }

    // Review M08 H2: Needs you for a partner's answer ends after yesterday and needs a known open item.
    @Test
    fun h2OldPartnerAnswerIsNotNeedsYou() {
        val old = answered("e1", day = today.minusDays(2))
        assertFalse(NeedsYouRules.needsYou(old, context()))
        assertTrue(NeedsYouRules.needsYou(answered("e1", day = today.minusDays(1)), context()))
        assertTrue(NeedsYouRules.needsYou(answered("e1"), context()))
    }

    @Test
    fun h2AnsweredOrUnknownItemIsNotNeedsYou() {
        // the daily item says "mine" (not in the open set), though the answers table is empty
        assertFalse(NeedsYouRules.needsYou(answered("e1"), context(open = emptySet())))
        // the item is unknown to this phone
        assertFalse(NeedsYouRules.needsYou(answered("e9"), context()))
    }

    // Review M08 L1: "both finished" is about both of us, so Include mine does not hide it.
    @Test
    fun l1CompletedRowShowsEvenWithoutIncludeMine() {
        val done = FeedBuilder.items(listOf(event("c1", FeedTypes.QUESTIONS_COMPLETED, actor = me)), context())
        assertEquals(1, FeedBuilder.filter(done, FeedFilters(), me, today).size)
        assertFalse(done.single().unread)
    }

    @Test
    fun titleComesFromTheQuestionOfTheRow() {
        val ctx = context().copy(titles = mapOf("item-e1" to "Dream trip?"))
        assertEquals("Dream trip?", FeedBuilder.items(listOf(answered("e1")), ctx).single().title)
    }

    @Test
    fun partnersRatingIsNeedsYouUntilIRateThatDay() {
        val rated = event("r1", FeedTypes.DAY_RATED)
        assertTrue(NeedsYouRules.needsYou(rated, context()))
        assertFalse(NeedsYouRules.needsYou(rated, context().copy(myRatedDays = setOf(today))))
    }

    @Test
    fun aPartnersRatingFromTwoDaysAgoIsNoLongerNeedsYou() {
        val old = event("r2", FeedTypes.DAY_RATED, day = today.minusDays(2))
        assertFalse(NeedsYouRules.needsYou(old, context()))
    }

    @Test
    fun myOwnRatingIsNeverNeedsYou() {
        val mine = event("r3", FeedTypes.DAY_RATED, actor = me)
        assertFalse(NeedsYouRules.needsYou(mine, context()))
    }

    @Test
    fun ritualEventsOpenTonightAndTheOthersOpenHome() {
        assertEquals(OpenTarget.Tonight, FeedTargets.of(event("t1", FeedTypes.DAY_RATED)))
        assertEquals(OpenTarget.Tonight, FeedTargets.of(event("t2", FeedTypes.RITUAL_COMPLETED)))
        assertEquals(OpenTarget.Home, FeedTargets.of(event("t3", FeedTypes.MOOD_SET)))
        assertEquals(OpenTarget.Home, FeedTargets.of(event("t4", FeedTypes.NUDGE_SENT)))
        assertEquals(OpenTarget.Home, FeedTargets.of(event("t5", FeedTypes.APPRECIATION_SENT)))
    }

    @Test
    fun newTypesGetTheirActivityColour() {
        assertEquals(ActivityType.Mood, FeedActivity.of(FeedTypes.MOOD_SET, null))
        assertEquals(ActivityType.Ritual, FeedActivity.of(FeedTypes.DAY_RATED, null))
        assertEquals(ActivityType.Ritual, FeedActivity.of(FeedTypes.RITUAL_COMPLETED, null))
        assertEquals(ActivityType.Appreciation, FeedActivity.of(FeedTypes.APPRECIATION_HEARTED, null))
        assertEquals(ActivityType.Nudge, FeedActivity.of(FeedTypes.NUDGE_SENT, null))
    }

    @Test
    fun l6APlannedAndChangedEventAsksOnce() {
        val created = event("c", FeedTypes.EVENT_CREATED, subjectId = "e1", at = noon)
        val updated = event("u", FeedTypes.EVENT_UPDATED, subjectId = "e1", at = noon.plusSeconds(60))
        val context =
            FeedContext(me = me, readEventIds = emptySet(), myAnswers = emptySet(), awaitingEventIds = setOf("e1"))
        val items = FeedBuilder.items(listOf(updated, created), context)
        assertEquals(listOf("u"), items.filter { it.needsYou }.map { it.event.id })
    }
}
