package com.hypergrapher.flove.core.data

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

private val START: Instant = Instant.parse("2026-12-16T17:00:00Z")
private const val LENGTH = 200_000

/** What Flove makes of Spotify's broadcast (docs/design/14-music.md 5.7). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CurrentSongTest {
    private fun song(
        id: String? = "spotify:track:" + "A".repeat(22),
        title: String? = "Paper Lanterns",
        at: Instant = START,
    ) = Intent(METADATA)
        .putExtra("id", id)
        .putExtra("track", title)
        .putExtra("artist", "Lale")
        .putExtra("length", LENGTH)
        .putExtra("timeSent", at.toEpochMilli())

    private fun state(
        playing: Boolean,
        position: Int,
        at: Instant,
    ) = Intent(PLAYBACK)
        .putExtra("playing", playing)
        .putExtra("playbackPosition", position)
        .putExtra("timeSent", at.toEpochMilli())

    private fun after(vararg intents: Intent) = intents.fold(SpotifySignal()) { state, intent -> state.after(intent) }

    @Test
    fun `a song plays from its start for as long as it is`() {
        val signal = after(song())
        assertTrue(signal.current(START.plusSeconds(60))!!.playing)
        assertFalse("an old last word says nothing about now", signal.current(START.plusSeconds(201))!!.playing)
        assertEquals("Lale", signal.current(START)!!.artist)
    }

    @Test
    fun `a paused song is the last one played, and goes on where it stopped`() {
        val paused = after(song(), state(playing = false, position = 60_000, at = START.plusSeconds(60)))
        assertFalse(paused.current(START.plusSeconds(61))!!.playing)
        val back = START.plusSeconds(600)
        val resumed = paused.after(state(playing = true, position = 60_000, at = back))
        assertTrue(resumed.current(back.plusSeconds(139))!!.playing)
        assertFalse(resumed.current(back.plusSeconds(141))!!.playing)
    }

    @Test
    fun `podcasts, adverts, own files and made-up ids are no song, but Spotify was heard`() {
        val others =
            listOf("spotify:episode:" + "A".repeat(22), "spotify:ad:1", "spotify:local:x", "spotify:track:short", null)
        others.forEach {
            val signal = after(song(), song(id = it))
            assertNull(it, signal.current(START))
            assertTrue(signal.heard)
        }
        assertNull(after(song(title = " ")).current(START))
    }

    @Test
    fun `without a word from Spotify there is nothing, and it was not heard`() {
        assertNull(SpotifySignal(installed = true).current(START))
        assertFalse(SpotifySignal(installed = true).heard)
    }
}
