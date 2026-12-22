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
}
