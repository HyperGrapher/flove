package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.model.music.SongClip
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** M21E: some seconds of a song, with a Spotify that only pretends (docs/design/14-music.md 6.2). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class ClipPlayerTest {
    private val song = SongRef(SongService.Spotify, "a".repeat(22))
    private val other = SongRef(SongService.Spotify, "b".repeat(22))
    private val clip = SongClip(song.id, startMs = 72_000, lengthMs = 10_000)

    private fun clips(block: suspend TestScope.(DataTestEnv) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.preferences.setSpotifyConnected(true)
            env.foreground.state.value = true
            env.playback
            block(env)
        }

    /** The clock and the waiting go on together. */
    private fun TestScope.pass(
        env: DataTestEnv,
        ms: Long,
    ) = repeat((ms / STEP).toInt()) {
        env.clock.current = env.clock.current.plusMillis(STEP)
        advanceTimeBy(STEP)
        runCurrent()
    }

    @Test
    fun `the clip starts at its second, silently until then, and Spotify pauses at its end`() =
        clips { env ->
            env.clipPlayer.toggle("r1") { clip }
            assertEquals(listOf(song), env.spotify.played)
            assertEquals("silent only for the jump", listOf(0, 9), env.mediaSound.volumes)
            assertEquals(
                72_000L,
                env.spotify.player.value
                    ?.positionMs,
            )
            pass(env, 5_000)
            assertEquals(0.5f, env.clipPlayer.state.value.progress, 0.02f)
            assertTrue(checkNotNull(env.spotify.player.value).playing)
            pass(env, 5_200)
            assertFalse(checkNotNull(env.spotify.player.value).playing)
            assertEquals(ClipPlayback(), env.clipPlayer.state.value)
        }

    @Test
    fun `a clip from the beginning needs no silence`() =
        clips { env ->
            env.clipPlayer.toggle("r1") { clip.copy(startMs = 0) }
            assertTrue(env.mediaSound.volumes.isEmpty())
            assertTrue(
                env.clipPlayer.state.value
                    .isOn("r1"),
            )
        }

    @Test
    fun `a second tap and leaving the page both pause Spotify`() =
        clips { env ->
            env.clipPlayer.toggle("r1") { clip }
            pass(env, 1_000)
            env.clipPlayer.toggle("r1") { clip }
            assertFalse(checkNotNull(env.spotify.player.value).playing)
            env.clipPlayer.toggle("r1") { clip }
            pass(env, 1_000)
            env.clipPlayer.stop()
            runCurrent()
            assertFalse(checkNotNull(env.spotify.player.value).playing)
            assertEquals("the volume is back", 9, env.mediaSound.volume)
        }

    @Test
    fun `another song chosen in Spotify ends the clip`() =
        clips { env ->
            env.clipPlayer.toggle("r1") { clip }
            pass(env, 1_000)
            env.spotify.nowPlaying(other)
            pass(env, 200)
            assertNull(env.clipPlayer.state.value.id)
        }

    @Test
    fun `nothing in Flove names a secret song until it is revealed`() =
        clips { env ->
            env.clipPlayer.toggle("r1", secret = true) { clip }
            assertNull(env.playback.state.value.player)
            assertFalse(env.playback.state.value.barVisible)
            val current = SpotifyCurrentSong(env.spotify, SpotifyBroadcast(env.context), env.secretSongs)
            assertNull(current.signals.first().song)
            env.secretSongs.reveal("r1")
            assertNotNull(env.playback.state.value.player)
            assertEquals(
                song,
                current.signals
                    .first()
                    .song
                    ?.let(HeardSong::ref),
            )
        }

    @Test
    fun `without a Spotify that can start songs nothing is asked for`() =
        clips { env ->
            env.preferences.setSpotifyConnected(false)
            var asked = false
            env.clipPlayer.toggle("r1") {
                asked = true
                clip
            }
            assertEquals(PlayResult.ConnectFirst, env.clipPlayer.state.value.problem)
            assertFalse(asked)
        }

    @Test
    fun `a Spotify that says nothing is not waited for forever`() =
        clips { env ->
            env.spotify.works = false
            env.clipPlayer.toggle("r1") { clip }
            assertTrue(env.clipPlayer.state.value.problem is PlayResult.Failed)
            assertEquals("the volume is back", 9, env.mediaSound.volume)
        }

    private companion object {
        const val STEP = 40L
    }
}
