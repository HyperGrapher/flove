package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.music.SongLookup
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.Track
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** The JSON of `song_list` and of the function `music`, as the phone reads it. */
class SongDtoTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `a song of the list`() {
        val song =
            json
                .decodeFromString<SongDto>(
                    """{"id":"s1","shared_by":"p","service":"youtube","external_id":"abc_DEF-123","own_title":null,
                    "own_artist":null,"note":"Ours","day":"2026-12-16","created_at":"2026-12-16T17:00:00.5+00:00",
                    "track":{"title":"Harbour","artist":"Mira","cover_url":"https://x.test/c.jpg","cover_w":480,
                    "cover_h":360,"duration_ms":null,"fetched_at":"2026-12-16T17:00:00+00:00"},
                    "reactions":[{"user_id":"me","reaction":"fire","created_at":"2026-12-16T18:00:00+00:00"},
                    {"user_id":"p","reaction":"newer","created_at":"2026-12-16T18:00:00+00:00"}]}""",
                ).toModel()!!
        assertEquals("Harbour" to "Mira", song.title to song.artist)
        assertEquals(LocalDate.of(2026, 12, 16), song.day)
        assertEquals(Instant.parse("2026-12-16T17:00:00.5Z"), song.createdAt)
        assertEquals(mapOf("me" to SongReaction.Fire), song.reactions)
        assertEquals(480, song.track?.coverWidth)
    }

    @Test
    fun `a service this version does not know is left out`() {
        val hum =
            """{"id":"s1","shared_by":"p","service":"hum","external_id":"x","created_at":"2026-12-16T17:00:00Z"}"""
        assertNull(json.decodeFromString<SongDto>(hum).toModel())
    }

    @Test
    fun `an answer with and without a name`() {
        val id = "A".repeat(22)
        val known =
            resolvedSong("""{"service":"spotify","external_id":"$id","lookup":"ok","title":"Lanterns"}""")
        assertEquals(SongRef(SongService.Spotify, id), known.ref)
        assertEquals(Track("Lanterns"), known.track)
        val unknown = resolvedSong("""{"service":"spotify","external_id":"$id","lookup":"unavailable"}""")
        assertNull(unknown.track)
        assertEquals(SongLookup.Unavailable, unknown.lookup)
    }
}
