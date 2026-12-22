package com.hypergrapher.flove.core.model.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** M15: Same Page's verdicts, the love map, the experiment's week, the check-up in the queue and in Explore. */
class LearnedRulesTest {
    private fun card(
        kind: String,
        mine: GameValue?,
        theirs: GameValue?,
    ) = RoundPrompt(
        id = "p",
        kind = kind,
        mine = mapOf("self" to GameAnswer(mine, passed = mine == null)),
        theirs = mapOf("self" to GameAnswer(theirs, passed = theirs == null)),
    )

    private fun samePage(prompt: RoundPrompt) = RoundRules.verdict("same_page", prompt)

    @Test
    fun aSliderIsAlignedWithinOneStep() {
        assertEquals(CardVerdict.Aligned, samePage(card("scale", GameValue(n = 2), GameValue(n = 3))))
        assertEquals(CardVerdict.WorthAChat, samePage(card("scale", GameValue(n = 2), GameValue(n = 4))))
        assertEquals(CardVerdict.Passed, samePage(card("scale", GameValue(n = 2), null)))
    }

    @Test
    fun aRankIsAlignedWithTwoSharedPicks() {
        val mine = GameValue(top = listOf("a", "b", "c"))
        assertEquals(CardVerdict.Aligned, samePage(card("rank", mine, GameValue(top = listOf("c", "d", "a")))))
        assertEquals(CardVerdict.WorthAChat, samePage(card("rank", mine, GameValue(top = listOf("c", "d", "e")))))
        assertEquals(setOf("a", "c"), RoundRules.sharedPicks(mine, GameValue(top = listOf("c", "d", "a"))))
    }

    @Test
    fun talkDecksCompareChoicesAndKeepTextsOpen() {
        fun talk(prompt: RoundPrompt) = RoundRules.verdict("grow_together", prompt)
        assertEquals(CardVerdict.Aligned, talk(card("choice", GameValue(option = "x"), GameValue(option = "x"))))
        assertEquals(CardVerdict.WorthAChat, talk(card("choice", GameValue(option = "x"), GameValue(option = "y"))))
        assertEquals(CardVerdict.Shared, talk(card("text", GameValue(text = "a"), GameValue(text = "b"))))
    }

    @Test
    fun theLoveMapFillsWithCardsAndOnlyKnowsSyncWhereWeGuessed() {
        val petals =
            LoveMapRules.petals(
                mapOf("trust" to AreaKnown(explored = 4), "support" to AreaKnown(explored = 20, same = 3, total = 4)),
            )
        assertEquals(13, petals.size)
        val trust = petals.single { it.area == "trust" }
        assertEquals(0.5f, trust.explored)
        assertNull(trust.inSync)
        val support = petals.single { it.area == "support" }
        assertEquals(1f, support.explored)
        assertEquals(0.75f, support.inSync)
        assertEquals(0f, petals.single { it.area == "novelty" }.explored)
    }

    @Test
    fun theBestAreasNeedEnoughGuesses() {
        val areas =
            mapOf(
                "trust" to AreaKnown(1, same = 1, total = 1),
                "support" to AreaKnown(4, same = 6, total = 8),
                "fun_play" to AreaKnown(4, same = 8, total = 8),
                "novelty" to AreaKnown(4, same = 1, total = 8),
            )
        assertEquals(listOf("fun_play", "support"), LoveMapRules.best(areas))
        assertTrue(LoveMapRules.best(emptyMap()).isEmpty())
    }

    @Test
    fun anExperimentLastsSevenDays() {
        val start = LocalDate.of(2026, 12, 22)
        val experiment = Experiment("e", "r", "walked", startsOn = start, endsOn = start.plusDays(6), today = start)
        assertEquals(7, experiment.days.size)
        assertEquals(0, experiment.dayIndex)
        assertFalse(experiment.over)
        assertFalse(experiment.copy(today = start.plusDays(6)).over)
        assertTrue(experiment.copy(today = start.plusDays(7)).over)
    }

    @Test
    fun aWaitingWishShowsAtOnce() {
        val round = GameRound(RoundCard("r", "grow_together", "d", "D", flow = "checkup"), RoundBody())
        val wish = GrowthWish("hd_heard", "talked more")
        val shown =
            PendingAnswers.apply(round, listOf(PendingTurn("r", PendingTurn.Action.Growth, growth = wish)))
        assertEquals(
            wish,
            shown.body.growth
                ?.mine,
        )
        assertNull(
            shown.body.growth
                ?.theirs,
        )
    }

    @Test
    fun aUsedCheckUpWaitsForTheNextMonth() {
        val used =
            GameDeck(
                "how",
                "grow_together",
                "How",
                flow = "checkup",
                eligible = 11,
                freeFrom = LocalDate.of(2027, 1, 1),
            )
        assertFalse(ExploreRules.canStart(used, premium = false))
        assertTrue("an open one goes on", ExploreRules.canStart(used.copy(openRound = "r"), premium = false))
        val other = GameDeck("map", "same_page", "Map", eligible = 11)
        val move = ExploreRules.yourMove(ExploreState(decks = listOf(used, other))) as YourMove.Pick
        assertEquals("map", move.deep?.key)
    }

    @Test
    fun theCallPromptIsWhatIsWorthAChat() {
        val far = card("scale", GameValue(n = 1), GameValue(n = 5)).copy(id = "far")
        val near = card("scale", GameValue(n = 1), GameValue(n = 1)).copy(id = "near")
        val card =
            RoundCard("r", "same_page", "d", "D", summary = GameSummary(gap = "far"), completedAt = Instant.EPOCH)
        assertEquals("far", RoundRules.callPrompt(GameRound(card, RoundBody(listOf(near, far))))?.id)
    }
}
