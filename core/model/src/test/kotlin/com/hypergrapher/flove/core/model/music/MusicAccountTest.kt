package com.hypergrapher.flove.core.model.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class MusicAccountTest {
    private val now = Instant.parse("2026-12-24T15:10:00Z")
    private val song = FoundSong(SongRef(SongService.Spotify, "a".repeat(22)), Track("Tide", durationMs = 200_000))

    private fun plays(vararg times: String) =
        RecentSong(song, times.map(Instant::parse)).plays(now, ZoneId.of("Europe/Berlin"))

    @Test
    fun `plays are counted by the day of this phone`() {
        assertEquals(Plays.Today(2), plays("2026-12-24T09:00:00Z", "2026-12-23T23:30:00Z"))
        assertEquals(Plays.Week(2), plays("2026-12-24T09:00:00Z", "2026-12-23T22:30:00Z"))
        assertEquals(Plays.Week(2), plays("2026-12-22T09:00:00Z", "2026-12-18T09:00:00Z", "2026-12-17T09:00:00Z"))
        assertEquals(Plays.Once(LocalDate.of(2026, 12, 23)), plays("2026-12-23T09:00:00Z", "2026-12-01T09:00:00Z"))
    }

    @Test
    fun `a song moves on by itself and is gone soon after its end`() {
        val listening = Listening(song, playing = true, positionMs = 60_000, at = now)
        assertEquals(90_000, listening.positionAt(now.plusSeconds(30)))
        assertEquals(200_000, listening.positionAt(now.plusSeconds(900)))
        assertTrue(listening.shows(now.plusSeconds(150)))
        assertFalse(listening.shows(now.plusSeconds(200)))
        val paused = listening.copy(playing = false)
        assertEquals(60_000, paused.positionAt(now.plusSeconds(30)))
        assertFalse(paused.shows(now))
    }
}
