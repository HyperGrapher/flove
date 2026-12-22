package com.hypergrapher.flove.feature.games

import com.hypergrapher.flove.core.model.games.GameAnswer
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.testing.GameFixtures
import com.hypergrapher.flove.core.testing.GrowFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Which page a round is on (docs/design/13-explore-games.md §7). */
class RoundPagesTest {
    private fun GameRound.answer(
        index: Int,
        role: String,
        answer: GameAnswer = GameAnswer(GameValue(option = "x")),
    ): GameRound {
        val prompts = prompts.toMutableList()
        prompts[index] = prompts[index].copy(mine = prompts[index].mine + (role to answer))
        return copy(body = body.copy(prompts = prompts))
    }

    @Test
    fun aRoundOpensAtTheFirstCardWithoutMyAnswer() {
        val place = RoundPages.start(GameFixtures.inPlay(GameFixtures.knowMe, 2))
        assertEquals(RoundPage.Play(2, "self"), RoundPages.page(GameFixtures.inPlay(GameFixtures.knowMe, 2), place))
    }

    @Test
    fun aHalfAnsweredKnowMeCardOpensAtTheGuess() {
        val round = GameFixtures.inPlay(GameFixtures.knowMe, 1).answer(1, "self")
        assertEquals(RoundPage.Play(1, "guess"), RoundPages.page(round, RoundPages.start(round)))
    }

    @Test
    fun knowMeAsksForMeThenForTheGuessThenForTheNextCard() {
        var round = GameFixtures.inPlay(GameFixtures.knowMe, 0).answer(0, "self")
        var place = RoundPages.afterAnswer(round, RoundPlace(index = 0), showCard = false)
        assertEquals(RoundPage.Play(0, "guess"), RoundPages.page(round, place))
        round = round.answer(0, "guess")
        place = RoundPages.afterAnswer(round, place, showCard = false)
        assertEquals(RoundPage.Play(1, "self"), RoundPages.page(round, place))
    }

    @Test
    fun aPassSkipsTheGuessToo() {
        val passed = GameAnswer(passed = true)
        val round = GameFixtures.inPlay(GameFixtures.knowMe, 0).answer(0, "self", passed).answer(0, "guess", passed)
        val place = RoundPages.afterAnswer(round, RoundPlace(index = 0), showCard = false)
        assertEquals(RoundPage.Play(1, "self"), RoundPages.page(round, place))
    }

    @Test
    fun theLastCardLeadsToReadyAndFinishedToWaiting() {
        val round = GameFixtures.inPlay(GameFixtures.thisOrThat, 4, 1)
        val place = RoundPages.afterAnswer(round, RoundPlace(index = 3), showCard = false)
        assertEquals(RoundPage.Ready, RoundPages.page(round, place))
        val finished = round.copy(card = round.card.copy(myFinishedAt = Instant.EPOCH))
        assertEquals(RoundPage.Waiting, RoundPages.page(finished, place))
    }

    @Test
    fun aCardLeftOutEarlierComesBackAfterTheLastOne() {
        val round = GameFixtures.inPlay(GameFixtures.thisOrThat, 1).answer(2, "self").answer(3, "self")
        val place = RoundPages.next(round, RoundPlace(index = 3))
        assertEquals(1, place.index)
    }

    @Test
    fun backGoesFromTheGuessToMyAnswerThenToTheCardBeforeThenNowhere() {
        val round = GameFixtures.inPlay(GameFixtures.knowMe, 1).answer(1, "self")
        val self = RoundPages.previous(round, RoundPlace(index = 1, role = "guess"))!!
        assertEquals(1 to "self", self.index to self.role)
        val before = RoundPages.previous(round, self)!!
        assertEquals(0 to "guess", before.index to before.role)
        assertNull(RoundPages.previous(round, RoundPlace(index = 0)))
    }

    @Test
    fun aLiveCardTurnsOverOnlyWhenItIsOpenAndTheSignalCame() {
        val round = GameFixtures.mostLikely
        val at = RoundPlace(index = 0, card = 0)
        assertEquals(RoundPage.Card(0, flipped = false), RoundPages.page(round, at))
        assertEquals(RoundPage.Card(0, flipped = true), RoundPages.page(round, at.copy(seen = setOf("m1"))))
        val sealed = GameFixtures.inPlay(round, 1, 0)
        assertEquals(RoundPage.Card(0, false), RoundPages.page(sealed, at.copy(seen = setOf("m1"))))
    }

    @Test
    fun theRevealGoesCardByCardToTheResults() {
        val round = GameFixtures.thisOrThat
        var place = RoundPages.start(round)
        val pages = mutableListOf<RoundPage>()
        repeat(4) {
            pages += RoundPages.page(round, place)
            place = RoundPages.beginReveal(round, place)
            place = place.copy(seen = place.seen + round.prompts[place.revealAt].id)
            assertTrue((RoundPages.page(round, place) as RoundPage.Reveal).flipped)
            place = RoundPages.nextReveal(round, place)
        }
        assertEquals((0..3).map { RoundPage.Reveal(it, false) }, pages)
        assertEquals(RoundPage.Results(fresh = true), RoundPages.page(round, place))
    }

    @Test
    fun cardsThatTurnedOverLiveAreNotRevealedAgain() {
        val all =
            GameFixtures.mostLikely.prompts
                .map { it.id }
                .toSet()
        val some = RoundPlace(seen = all - "m3")
        assertEquals(RoundPage.Reveal(2, false), RoundPages.page(GameFixtures.mostLikely, some))
        assertEquals(RoundPage.Results(true), RoundPages.page(GameFixtures.mostLikely, some.copy(seen = all)))
    }

    @Test
    fun aRevealedRoundOpensAtItsResults() {
        val card = GameFixtures.knowMe.card.copy(myRevealedAt = Instant.EPOCH)
        val past = GameFixtures.knowMe.copy(card = card)
        assertEquals(RoundPage.Results(fresh = false), RoundPages.page(past, RoundPages.start(past)))
    }

    @Test
    fun anEndedRoundSaysSo() {
        val round = GameFixtures.inPlay(GameFixtures.knowMe, 1)
        val ended = round.copy(card = round.card.copy(status = "ended"))
        assertEquals(RoundPage.Ended, RoundPages.page(ended, RoundPages.start(ended)))
    }

    // --- Grow Together's check-up and the wishes

    @Test
    fun aCheckUpAsksForTheRatingsThenTheAreaThenTheWish() {
        val rating = GameFixtures.inPlay(GrowFixtures.checkUp, 3)
        assertEquals(RoundPage.CheckUp(CheckUpStage.Rate), RoundPages.page(rating, RoundPages.start(rating)))
        val rated = GameFixtures.inPlay(GrowFixtures.checkUp, 8)
        val pick = RoundPages.start(rated)
        assertEquals(RoundPage.CheckUp(CheckUpStage.Pick), RoundPages.page(rated, pick))
        assertEquals(CheckUpStage.Rate, RoundPages.previous(rated, pick)!!.stage)
        assertEquals(CheckUpStage.Pick, RoundPages.previous(rated, RoundPlace(stage = CheckUpStage.Wish))!!.stage)
        assertNull(RoundPages.previous(rated, RoundPlace(stage = CheckUpStage.Rate)))
    }

    @Test
    fun wishesAndRatingsAreShownTogetherAndNeverCardByCard() {
        for (round in listOf(GrowFixtures.wishList, GrowFixtures.noWishes, GrowFixtures.checkUp)) {
            val place = RoundPages.start(round)
            assertEquals(RoundPage.Together, RoundPages.page(round, place))
            assertEquals(place, RoundPages.beginReveal(round, place))
            assertEquals(RoundPage.Results(fresh = true), RoundPages.page(round, RoundPages.nextReveal(round, place)))
        }
    }

    @Test
    fun samePageAndTheTalkDeckAreRevealedCardByCard() {
        for (round in listOf(GrowFixtures.samePage, GrowFixtures.repairKit)) {
            assertEquals(RoundPage.Reveal(0, false), RoundPages.page(round, RoundPages.start(round)))
        }
    }
}
