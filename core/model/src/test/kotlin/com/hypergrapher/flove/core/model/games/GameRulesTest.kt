package com.hypergrapher.flove.core.model.games

import com.hypergrapher.flove.core.model.games.RoundPrompt.Companion.ROLE_GUESS
import com.hypergrapher.flove.core.model.games.RoundPrompt.Companion.ROLE_SELF
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GameRulesTest {
    private val t0 = Instant.parse("2026-12-20T10:00:00Z")

    private fun deck(
        key: String,
        type: GameType,
        premium: Boolean = false,
        fresh: Int = 10,
        eligible: Int = 10,
        played: Instant? = null,
        open: String? = null,
    ) = GameDeck(
        key = key,
        typeKey = type.key,
        title = key,
        premium = premium,
        fresh = fresh,
        eligible = eligible,
        lastPlayedAt = played,
        openRound = open,
    )

    private fun card(
        id: String,
        type: GameType = GameType.KnowMe,
        status: String = RoundCard.STATUS_ACTIVE,
        mine: Instant? = null,
        partner: Instant? = null,
        created: Instant = t0,
    ) = RoundCard(
        id = id,
        typeKey = type.key,
        deck = "d",
        title = "D",
        status = status,
        myFinishedAt = mine,
        partnerFinishedAt = partner,
        createdAt = created,
    )

    private val little = deck("little-things", GameType.KnowMe)
    private val debates = deck("tiny-debates", GameType.ThisOrThat)
    private val warm = deck("warm-up-to-real", GameType.DeepTalk)
    private val night = deck("after-midnight", GameType.DeepTalk, premium = true)

    private fun value(option: String) = GameAnswer(GameValue(option = option))

    private fun hearts(n: Int) = GameAnswer(GameValue(n = n))

    private fun who(who: String) = GameAnswer(GameValue(who = who))

    // --- Your move ---

    @Test
    fun aNewCoupleIsOfferedLittleThingsAndWarmUpToReal() {
        val move = ExploreRules.yourMove(ExploreState(decks = listOf(little, debates, warm, night)))
        assertEquals(YourMove.Pick(little, warm), move)
    }

    @Test
    fun aRoundToRevealWinsOverMyTurnAndMyTurnOverSomethingNew() {
        val turn = card("turn")
        val state =
            ExploreState(
                decks = listOf(little),
                open = listOf(turn),
                reveal = listOf(card("done", status = "complete")),
            )
        assertEquals("done", (ExploreRules.yourMove(state) as YourMove.Reveal).round.id)
        assertEquals("turn", (ExploreRules.yourMove(state.copy(reveal = emptyList())) as YourMove.Turn).round.id)
        val waiting = state.copy(reveal = emptyList(), open = listOf(card("w", mine = t0)))
        assertTrue(ExploreRules.yourMove(waiting) is YourMove.Pick)
    }

    @Test
    fun theRoundMyPartnerAlreadyPlayedComesFirst() {
        val state =
            ExploreState(open = listOf(card("newer", created = t0.plusSeconds(60)), card("played", partner = t0)))
        assertEquals("played", (ExploreRules.yourMove(state) as YourMove.Turn).round.id)
    }

    @Test
    fun picksRotateAndNeverOfferALockedOrEmptyDeck() {
        val state =
            ExploreState(decks = listOf(little.copy(lastPlayedAt = t0), debates, night, warm.copy(eligible = 3)))
        assertEquals(YourMove.Pick(debates, null), ExploreRules.yourMove(state))
        assertEquals(night, (ExploreRules.yourMove(state.copy(premium = true)) as YourMove.Pick).deep)
    }

    // --- decks, moods, live ---

    @Test
    fun theGridStartsWithOpenRoundsThenTheFreshestDecks() {
        val decks =
            listOf(
                deck("a", GameType.KnowMe, fresh = 2),
                deck("b", GameType.KnowMe, fresh = 9, premium = true),
                deck("c", GameType.KnowMe, fresh = 9),
                deck("d", GameType.KnowMe, fresh = 0, open = "r"),
                deck("e", GameType.KnowMe, fresh = 20, eligible = 3),
                deck("f", GameType.KnowMe, fresh = 1),
                deck("g", GameType.KnowMe, fresh = 0),
            )
        assertEquals(
            listOf("d", "c", "b", "a", "f", "g"),
            ExploreRules.gridDecks(ExploreState(decks = decks)).map { it.key },
        )
    }

    @Test
    fun onlyMoodsOfLiveTypesGetAChip() {
        val live = listOf(GameType.KnowMe, GameType.ThisOrThat, GameType.MostLikely, GameType.DeepTalk)
        assertEquals(listOf(GameMood.Laugh, GameMood.Learn, GameMood.Deep), ExploreRules.moodChips(live))
        assertFalse(GameMood.Laugh in ExploreRules.moods(GameType.DeepTalk))
    }

    @Test
    fun playLiveUsesTheTypeWePlayedLast() {
        val types = listOf(GameTypeInfo("know_me", 8, true), GameTypeInfo("this_or_that", 12, true))
        val state = ExploreState(types = types, decks = listOf(little, debates.copy(lastPlayedAt = t0), warm))
        assertEquals("tiny-debates", ExploreRules.liveDeck(state)?.key)
        assertEquals("little-things", ExploreRules.liveDeck(state.copy(decks = listOf(little, warm)))?.key)
    }

    // --- playing ---

    private fun round(
        type: GameType,
        vararg prompts: RoundPrompt,
    ) = GameRound(card("r", type), RoundBody(prompts.toList()))

    @Test
    fun knowMeAsksAboutMeThenForMyGuess() {
        val start = round(GameType.KnowMe, RoundPrompt("1"), RoundPrompt("2"))
        assertEquals(RoundStep.Answer(0, ROLE_SELF), RoundRules.step(start))
        val self = PendingTurn("r", PendingTurn.Action.Answer, "1", ROLE_SELF, GameValue(option = "x"))
        val afterSelf = PendingAnswers.apply(start, listOf(self))
        assertEquals(RoundStep.Answer(0, ROLE_GUESS), RoundRules.step(afterSelf))
        assertEquals(0, afterSelf.card.myDone)
        val afterBoth = PendingAnswers.apply(afterSelf, listOf(self.copy(role = ROLE_GUESS)))
        assertEquals(RoundStep.Answer(1, ROLE_SELF), RoundRules.step(afterBoth))
        assertEquals(1, afterBoth.card.myDone)
    }

    @Test
    fun aPassCoversBothRolesAndTheLastCardLeadsToFinishing() {
        val start = round(GameType.KnowMe, RoundPrompt("1"))
        val passed = PendingAnswers.apply(start, listOf(PendingTurn("r", PendingTurn.Action.Pass, "1")))
        assertTrue(
            passed.prompts
                .single()
                .mine.values
                .all { it.passed },
        )
        assertEquals(RoundStep.ReadyToFinish, RoundRules.step(passed))
        val finished = PendingAnswers.apply(passed, listOf(PendingTurn("r", PendingTurn.Action.Finish)))
        assertEquals(RoundStep.Waiting, RoundRules.step(finished))
    }

    @Test
    fun waitingAnswersOfOtherRoundsAreIgnored() {
        val start = round(GameType.ThisOrThat, RoundPrompt("1"))
        assertEquals(start, PendingAnswers.apply(start, listOf(PendingTurn("other", PendingTurn.Action.Finish))))
    }

    @Test
    fun anOpenCardCanNoLongerChange() {
        val sealed = RoundPrompt("1", mine = mapOf(ROLE_SELF to value("x")))
        val r = round(GameType.DeepTalk, sealed, sealed.copy(id = "2", open = true))
        assertTrue(RoundRules.editable(r, r.prompts[0]))
        assertFalse(RoundRules.editable(r, r.prompts[1]))
    }

    @Test
    fun rungsKnowWhoIsWhere() {
        val answered = mapOf(ROLE_SELF to GameAnswer(GameValue(text = "a")))
        val rungs =
            RoundRules.rungs(
                round(
                    GameType.DeepTalk,
                    RoundPrompt("1", depth = 1, mine = answered, partnerDone = true, open = true),
                    RoundPrompt("2", depth = 2, mine = answered),
                    RoundPrompt("3", depth = 2, partnerDone = true),
                ),
            )
        assertEquals(listOf(1, 2), rungs.map { it.depth })
        assertTrue(rungs[0].open)
        assertFalse(rungs[1].open)
        assertEquals(1 to 1, rungs[1].mineDone to rungs[1].partnerDone)
    }

    // --- verdicts ---

    private fun knowMe(
        mine: Pair<GameAnswer, GameAnswer>,
        theirs: Pair<GameAnswer, GameAnswer>,
    ) = RoundRules.verdict(
        "know_me",
        RoundPrompt(
            "1",
            mine = mapOf(ROLE_SELF to mine.first, ROLE_GUESS to mine.second),
            theirs = mapOf(ROLE_SELF to theirs.first, ROLE_GUESS to theirs.second),
        ),
    )

    @Test
    fun knowMeComparesEachGuessWithTheOthersAnswer() {
        assertEquals(CardVerdict.SyncBoth, knowMe(value("a") to value("b"), value("b") to value("a")))
        assertEquals(CardVerdict.Sync, knowMe(value("a") to value("b"), value("b") to value("c")))
        assertEquals(CardVerdict.NowYouKnow, knowMe(value("a") to value("a"), value("b") to value("b")))
        assertEquals(CardVerdict.Close, knowMe(hearts(3) to hearts(4), hearts(5) to hearts(1)))
        assertEquals(
            CardVerdict.Passed,
            knowMe(
                GameAnswer(passed = true) to GameAnswer(passed = true),
                value("a") to value("a"),
            ),
        )
    }

    @Test
    fun otherTypesCompareOneAnswerEach() {
        fun verdict(
            type: GameType,
            mine: GameAnswer,
            theirs: GameAnswer,
        ) = RoundRules.verdict(
            type.key,
            RoundPrompt(
                "1",
                mine = mapOf(ROLE_SELF to mine),
                theirs =
                    mapOf(ROLE_SELF to theirs),
            ),
        )
        assertEquals(CardVerdict.SamePick, verdict(GameType.ThisOrThat, value("l"), value("l")))
        assertEquals(CardVerdict.TinyDebate, verdict(GameType.ThisOrThat, value("l"), value("r")))
        assertEquals(CardVerdict.BothSaidMe, verdict(GameType.MostLikely, who("me"), who("me")))
        assertEquals(CardVerdict.AgreeOne, verdict(GameType.MostLikely, who("me"), who("partner")))
        assertEquals(CardVerdict.AgreeBoth, verdict(GameType.MostLikely, who("both"), who("both")))
        assertEquals(CardVerdict.Differ, verdict(GameType.MostLikely, who("partner"), who("partner")))
        assertEquals(CardVerdict.Differ, verdict(GameType.MostLikely, who("me"), who("both")))
        assertEquals(
            CardVerdict.Shared,
            verdict(GameType.DeepTalk, GameAnswer(GameValue(text = "a")), GameAnswer(GameValue(text = "b"))),
        )
        assertEquals(
            CardVerdict.Passed,
            verdict(GameType.DeepTalk, GameAnswer(deleted = true), GameAnswer(GameValue(text = "b"))),
        )
    }

    @Test
    fun theStripReadsTheStoredResult() {
        val items =
            listOf(
                ResultItem("1", guesses = mapOf("a" to "new", "b" to "same")),
                ResultItem("2", guesses = mapOf("a" to "new", "b" to "new")),
                ResultItem("3", guesses = mapOf("a" to null, "b" to null)),
                ResultItem("4", verdict = "both_me"),
                ResultItem("5", verdict = "debate"),
                ResultItem("6"),
            )
        assertEquals(listOf(true, false, null, true, false, null), RoundRules.strip(GameSummary(items = items)))
    }

    @Test
    fun theCallPromptIsTheOneWeReactedTo() {
        val both = mapOf(ROLE_SELF to GameAnswer(GameValue(text = "a")))
        val a = RoundPrompt("a", depth = 1, mine = both, theirs = both, myReaction = "love")
        val b = RoundPrompt("b", depth = 3, mine = both, theirs = both)
        assertEquals("a", RoundRules.callPrompt(round(GameType.DeepTalk, a, b))?.id)
        assertEquals("b", RoundRules.callPrompt(round(GameType.DeepTalk, a.copy(myReaction = null), b))?.id)
        assertNull(RoundRules.callPrompt(round(GameType.DeepTalk)))
    }

    @Test
    fun theServersJsonIsRead() {
        val json = Json { ignoreUnknownKeys = true }
        val text =
            """{"id":"r","type":"know_me","deck":"little-things","title":"Little Things","status":"complete","later":1,
            "completed_at":"2026-12-22T19:04:05.123456+00:00","summary":{"count":11,"total":16,"new":5,"areas":{},
            "items":[{"id":"p","guesses":{"u":"same","v":null}}],"learned":[{"id":"p","about":"u","value":{"n":3}}]}}"""
        val card = json.decodeFromString(RoundCard.serializer(), text)
        assertEquals(Instant.parse("2026-12-22T19:04:05.123456Z"), card.completedAt)
        assertEquals(
            3,
            card.summary
                ?.learned
                ?.single()
                ?.value
                ?.n,
        )
        assertEquals(
            card,
            json.decodeFromString(RoundCard.serializer(), json.encodeToString(RoundCard.serializer(), card)),
        )
    }
}
