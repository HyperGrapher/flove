package com.hypergrapher.flove.core.model.games

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * What the server functions really return, captured from a local database: a Know Me round of two test accounts, first
 * untouched, then complete with every guess right. A renamed field would otherwise only show as an empty screen.
 */
class ServerShapesTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun file(name: String): JsonObject =
        json.parseToJsonElement(checkNotNull(javaClass.getResource("/games/$name.json")).readText()).jsonObject

    private fun round(name: String): GameRound {
        val data = file(name)
        return GameRound(
            json.decodeFromJsonElement(RoundCard.serializer(), data),
            json.decodeFromJsonElement(RoundBody.serializer(), data),
        )
    }

    @Test
    fun aRoundInPlay() {
        val round = round("round_playing")
        assertEquals(GameType.KnowMe, round.card.type)
        assertTrue(round.card.active)
        assertEquals(8, round.prompts.size)
        assertTrue(
            round.prompts.all { it.body.self.isNotBlank() && !it.open && it.mine.isEmpty() && it.theirs.isEmpty() },
        )
        assertEquals(RoundStep.Answer(0, "self"), RoundRules.step(round))
        assertNotNull(round.body.deckInfo)
    }

    @Test
    fun aFinishedRound() {
        val round = round("round_complete")
        assertTrue(round.card.complete)
        assertNull(round.card.myRevealedAt)
        assertTrue(round.card.partnerFinishedAt!!.isAfter(Instant.EPOCH))
        assertEquals(16, round.card.summary!!.count)
        assertEquals("love", round.prompts[0].partnerReaction)
        assertTrue(round.prompts.all { RoundRules.verdict("know_me", it) == CardVerdict.SyncBoth })
        val choice = round.prompts.first { it.kind == "choice" }
        val picked = choice.theirs["self"]!!.value!!.option
        assertTrue(
            choice.body.options
                .first { it.key == picked }
                .let { it.label.isNotBlank() && it.icon != null },
        )
        val areas = round.body.areaSync!!.values
        assertEquals(16, areas.sumOf { it.same })
    }

    @Test
    fun explore() {
        val state = json.decodeFromJsonElement(ExploreState.serializer(), file("explore"))
        assertEquals(4, state.types.size)
        assertEquals(8, state.decks.size)
        assertEquals(1, state.open.size)
        assertEquals(1, state.story.rounds)
        val played = state.decks.first { it.key == "little-things" }
        assertEquals(8 to 8, played.seen to played.fresh)
        assertNotNull(played.lastPlayedAt)
    }

    @Test
    fun samePage() {
        val round = round("same_page")
        assertEquals(GameType.SamePage, round.card.type)
        val slider = round.prompts.first { it.kind == RoundRules.KIND_SCALE }
        assertTrue(!slider.body.low.isNullOrBlank() && !slider.body.high.isNullOrBlank())
        val rank = round.prompts.first { it.kind == RoundRules.KIND_RANK }
        assertEquals(
            3,
            rank.theirs["self"]!!
                .value!!
                .top!!
                .size,
        )
        // the phone and the server judge the cards alike
        val server =
            round.card.summary!!
                .items
                .associate { it.id to it.verdict }
        val phone = round.prompts.associate { it.id to RoundRules.verdict("same_page", it) }
        assertEquals(server.mapValues { (_, v) -> v == "aligned" }, phone.mapValues { it.value == CardVerdict.Aligned })
        assertEquals(CardVerdict.WorthAChat, RoundRules.verdict("same_page", RoundRules.gap(round)!!))
    }

    @Test
    fun aWishListNamesOnlySharedWishes() {
        val round = round("wish_list")
        assertTrue(round.prompts.all { it.theirs.isEmpty() })
        val shared = RoundRules.named(round)
        assertEquals(round.card.summary!!.count, shared.size)
        assertTrue(shared.all { it.mine["self"]!!.value!!.consent == "yes" && it.body.icon != null })
    }

    @Test
    fun aCheckUp() {
        val round = round("check_up")
        assertTrue(round.card.checkUp)
        assertTrue(round.prompts.all { it.theirs.isEmpty() && it.mine["self"]!!.value!!.n in 1..4 })
        val growth = round.body.growth!!
        assertTrue(round.prompts.any { it.key == growth.mine!!.focusArea })
        assertTrue(round.prompts.any { it.key == growth.theirs!!.focusArea })
        val experiment = round.body.experiment!!
        assertEquals(growth.theirs!!.wish, experiment.title)
        assertEquals(7 to 0, experiment.days.size to experiment.dayIndex)
        assertEquals(2, experiment.wishes.size)
    }

    @Test
    fun exploreWithAUsedCheckUp() {
        val state = json.decodeFromJsonElement(ExploreState.serializer(), file("explore_limited"))
        assertEquals(7 to 14, state.types.size to state.decks.size)
        val checkUp = state.decks.single { it.checkUp }
        assertEquals(1, checkUp.freeFrom!!.dayOfMonth)
        assertEquals(false, ExploreRules.canStart(checkUp, premium = false))
        assertTrue(state.story.wishes > 0)
    }

    @Test
    fun whatWeHaveLearned() {
        val learned = json.decodeFromJsonElement(LearnedSummary.serializer(), file("learned"))
        assertEquals(13, LoveMapRules.petals(learned.areas).count { it.explored > 0f })
        val thing = learned.learned!!.first()
        assertNotNull(thing.body.labelOf(thing.value.option))
        assertEquals(learned.strengthCount, learned.strengths!!.size)
        assertEquals(learned.story.wishes, learned.wishes!!.size)
        assertNotNull(learned.experiment)
        val history = json.decodeFromJsonElement(GameHistory.serializer(), file("history_premium"))
        assertEquals(1, history.timeline!!.knowMe.size)
        assertEquals(1, history.timeline.byType["wish_list"])
    }

    @Test
    fun aDeckAndTheHistory() {
        val deck = json.decodeFromJsonElement(DeckPrompts.serializer(), file("deck"))
        assertEquals(8, deck.seen.size)
        assertTrue(deck.teasers.isNotEmpty() && deck.teasers.all { it.text.isNotBlank() })
        val history = json.decodeFromJsonElement(GameHistory.serializer(), file("history"))
        assertEquals(
            1,
            history.rounds
                .single()
                .summary!!
                .let { it.count / it.total },
        )
    }

    @Test
    fun aCheckInWeBothFinished() {
        val checkIn = json.decodeFromJsonElement(CheckIn.serializer(), file("checkin"))
        assertTrue(checkIn.open && checkIn.mineDone && checkIn.partnerDone && !checkIn.revealed)
        assertEquals(6, checkIn.cards.size)
        assertEquals(CheckInRules.Closeness.BothClose, CheckInRules.closeness(checkIn))
        assertEquals(
            "The call",
            checkIn.cards
                .first { it.question.key == "moment" }
                .mine
                ?.text,
        )
        assertTrue(checkIn.cards.all { it.question.self.isNotBlank() && it.question.reveal.isNotBlank() })
    }

    @Test
    fun theStateOfTheExtras() {
        val state = json.decodeFromJsonElement(ExtrasState.serializer(), file("extras"))
        assertEquals(CheckInStage.Reveal, CheckInRules.stage(state.checkin))
        // last week's, finished by the other only (review M16 H1)
        assertEquals(state.lateCheckin, CheckInRules.current(state))
        assertEquals(CheckInStage.PartnerFirst, CheckInRules.stage(state.lateCheckin))
        assertEquals(true, state.lateCheckin?.late)
        assertEquals(7, state.ways.size)
        assertEquals(5, state.steps.size)
        assertEquals(state.ways.take(3).map { it.key }, state.cup.mine?.top3)
        assertEquals(CupRules.top3(state.ways, state.cup.mine!!.scores), state.cup.mine?.top3)
        assertNotNull(state.cup.partner)
        assertEquals(1, state.matches.size)
        assertEquals("Northern lights", state.bucket.single().title)
    }

    @Test
    fun theNextDateIdeas() {
        val ideas = json.decodeFromJsonElement(DateIdeas.serializer(), file("date_ideas"))
        assertEquals(3, ideas.ideas.size)
        assertTrue(ideas.ideas.all { it.title.isNotBlank() && it.text.isNotBlank() && it.tags.isNotEmpty() })
        assertEquals(40, ideas.locked)
    }
}
