package com.hypergrapher.flove.core.model.music

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** M21E: where a clip may start, and what the server says about "Who sent it?" (docs/design/14-music.md 6.2). */
class SongClipsTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `a clip starts on a whole second and never runs past the end of the song`() {
        assertEquals(72_000, ClipRules.start(72_900, 10_000, 212_000))
        assertEquals(0, ClipRules.start(-5_000, 10_000, 212_000))
        assertEquals(202_000, ClipRules.start(300_000, 10_000, 212_000))
        assertEquals("a song shorter than its clip", 0, ClipRules.start(3_000, 20_000, 12_000))
        assertEquals("nobody knows how long it is", 300_000, ClipRules.start(300_000, 10_000, null))
    }

    @Test
    fun `five more seconds make the clip longer`() {
        val round =
            json.decodeFromString<GuessRound>(
                """{"id":"r","kind":"clip","sender":"p","guesser":"m","status":"sent","start_ms":72000,"clip_ms":10000,
                "extra_used":2,"sent_at":"2026-12-24T18:00:00Z","card":null,"plays":3}""",
            )
        assertTrue(round.isClip)
        assertEquals(20_000, round.clipLengthMs)
        assertNull("no title before the guess", round.title)
    }

    @Test
    fun `an answer is right about the person, the month, or both`() {
        val list =
            json.decodeFromString<WhoList>(
                """{"songs":14,"needed":12,"rounds":[{"id":"w","started_by":"p","created_at":"2026-12-24T18:00:00+00:00",
                "answered":["p","m"],"questions":[
                {"song_id":"s1","shared_by":"p","note":"our balcony","month":"2026-06-01","months":["2026-05-01","2026-06-01","2026-09-01"],
                "card":{"service":"youtube","external_id":"abcdefghijk","title":"Paper Lanterns","artist":null,"spotify_id":"AAAAAAAAAAAAAAAAAAAAAA"}},
                {"song_id":"s2","shared_by":"m","month":"2026-09-01","months":["2026-06-01","2026-08-01","2026-09-01"],
                "card":{"service":"youtube","external_id":"bbbbbbbbbbb","title":"Blue Kitchen"}}],
                "answers":{"m":{"s1":{"who":"p","month":"2026-05-01"},"s2":{"who":"p","month":"2026-09-01"}}}}]}""",
            )
        val round = list.rounds.single()
        assertTrue(list.enough)
        assertFalse(round.waitsFor("m"))
        assertEquals(1, round.people("m"))
        assertEquals(1, round.months("m"))
        assertEquals("nothing is known about the partner's", 0, round.people("p"))
        assertEquals(
            "Spotify plays its own version",
            "AAAAAAAAAAAAAAAAAAAAAA",
            round.questions[0]
                .card.spotifyRef
                ?.id,
        )
        assertNull("Spotify doesn't have it", round.questions[1].card.spotifyRef)
    }
}
