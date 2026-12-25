package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.model.music.ListenSession
import com.hypergrapher.flove.core.model.music.ListenState
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.Track
import com.hypergrapher.flove.core.network.ListenSignal
import com.hypergrapher.flove.core.testing.TestClock
import com.hypergrapher.flove.core.testing.listenSong
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.util.ArrayDeque
import kotlin.coroutines.resume

/** M21G: two phones, one song (docs/design/14-music.md 8). The other phone is the pretended server. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class ListenTogetherTest {
    private fun tune(letter: Char) =
        PlayableSong(
            SongRef(SongService.Spotify, letter.toString().repeat(22)),
            track = Track("Song $letter", "Northlight", durationMs = 200_000),
        )

    private val ferry = tune('a')
    private val sunday = tune('b')
    private val bus = tune('c')

    /** The server is 7 seconds ahead of this phone, and [canPlay] says whether my Spotify can start songs. */
    private fun together(
        canPlay: Boolean = true,
        block: suspend TestScope.(DataTestEnv) -> Unit,
    ) = runTest(UnconfinedTestDispatcher()) {
        val env = DataTestEnv(backgroundScope)
        env.listenCouple =
            object : CurrentCouple {
                override val coupleId = flowOf("couple1")
            }
        env.preferences.setSpotifyConnected(true)
        env.spotify.canPlay = canPlay
        env.spotify.names = { ref -> listOf(ferry, sunday, bus).first { it.ref == ref }.track!! }
        env.listenSource.ahead = Duration.ofSeconds(7)
        env.playback
        env.inStep
        block(env)
    }

    private fun TestScope.pass(
        env: DataTestEnv,
        ms: Long,
    ) = repeat((ms / STEP).toInt()) {
        env.clock.current = env.clock.current.plusMillis(STEP)
        advanceTimeBy(STEP)
        runCurrent()
    }

    /** My partner invited me and I say yes. */
    private suspend fun TestScope.listening(env: DataTestEnv) {
        env.listenSource.session =
            ListenSession(
                "s1",
                ListenState.Invited,
                PARTNER.id,
                env.listenSource.now(),
                listenSong(ferry, PARTNER.id),
                queue = listOf(listenSong(sunday, PARTNER.id)),
                positionMs = 30_000,
                changedAt = env.listenSource.now(),
                here = setOf(PARTNER.id),
            )
        env.listen.refresh()
        env.listen.join()
        pass(env, 1_500)
    }

    private val DataTestEnv.player get() = checkNotNull(spotify.player.value)
    private val DataTestEnv.at get() = player.positionAt(clock.now())
    private val DataTestEnv.should get() = listenSource.session!!.positionAt(listenSource.now())

    private fun DataTestEnv.partner(what: (ListenSession) -> ListenSession) {
        listenSource.change(what)
        listenRoom.incoming.tryEmit(ListenSignal.Again)
    }

    @Test
    fun `the clock takes the fastest of uneven answers`() =
        runTest {
            val clock = TestClock()
            val time = ServerClock(clock)
            val ahead = Duration.ofMinutes(-3)
            val ways = ArrayDeque(listOf(900L to 100L, 40L to 40L, 200L to 1_800L, 0L to 700L, 300L to 300L))
            time.measure {
                val (there, back) = ways.removeFirst()
                clock.current = clock.current.plusMillis(there)
                val said = clock.now() + ahead
                clock.current = clock.current.plusMillis(back)
                said
            }
            assertEquals(clock.now() + ahead, time.now())
            time.measure { throw IOException("offline") }
            assertEquals("no answer changes nothing", clock.now() + ahead, time.now())
        }

    @Test
    fun `my yes loads the song silently, and both begin at the same moment of the server`() =
        together { env ->
            env.listenSource.session = null
            listening(env)
            assertEquals(listOf(ferry.ref), env.spotify.played)
            assertEquals("not a sound before", listOf(0, 9), env.mediaSound.volumes)
            assertEquals(listOf("join", "ready"), env.listenSource.asked)
            pass(env, 3_000)
            assertTrue(env.player.playing)
            assertEquals(env.should.toDouble(), env.at.toDouble(), 100.0)
        }

    @Test
    fun `my partner's pause, jump and next song arrive here`() =
        together { env ->
            listening(env)
            pass(env, 2_000)
            env.partner { it.copy(playing = false, positionMs = 42_000, changedAt = env.listenSource.now()) }
            pass(env, 500)
            assertFalse(env.player.playing)
            pass(env, 1_000)
            assertEquals(42_000, env.at)
            env.partner { it.copy(playing = true, positionMs = 90_000, changedAt = env.listenSource.now()) }
            pass(env, 2_000)
            assertTrue(env.player.playing)
            assertEquals(env.should.toDouble(), env.at.toDouble(), 100.0)
            env.listen.next()
            pass(env, 3_000)
            assertEquals(sunday.ref, env.player.ref)
            assertEquals(env.should.toDouble(), env.at.toDouble(), 100.0)
        }

    @Test
    fun `a small drift stays, a big one is set right, but not every moment`() =
        together { env ->
            listening(env)
            pass(env, 12_000)

            fun drift(ms: Long) {
                env.spotify.player.value = env.player.copy(positionMs = env.at + ms, at = env.clock.now())
            }
            drift(-1_000)
            pass(env, 1_000)
            assertEquals(env.should - 1_000.0, env.at.toDouble(), 100.0)
            drift(-1_000)
            pass(env, 1_000)
            assertEquals(env.should.toDouble(), env.at.toDouble(), 100.0)
            drift(-2_000)
            pass(env, 2_000)
            assertEquals("corrected a moment ago", env.should - 2_000.0, env.at.toDouble(), 100.0)
            pass(env, 9_000)
            assertEquals(env.should.toDouble(), env.at.toDouble(), 100.0)
            assertEquals("nobody was told", listOf("join", "ready"), env.listenSource.asked)
        }

    @Test
    fun `what I do in Spotify itself counts for both`() =
        together { env ->
            listening(env)
            pass(env, 5_000)
            env.spotify.pause()
            pass(env, 500)
            assertFalse(env.listenSource.session!!.playing)
            pass(env, 2_000)
            env.spotify.resume()
            pass(env, 500)
            assertTrue(env.listenSource.session!!.playing)
            pass(env, 2_000)
            env.spotify.seekTo(120_000)
            pass(env, 2_000)
            assertEquals(122_000.0, env.should.toDouble(), 600.0)
            env.spotify.nowPlaying(bus.ref)
            pass(env, 3_000)
            assertEquals("a skip goes to our list", sunday.ref, env.player.ref)
            pass(env, 1_000)
            env.spotify.nowPlaying(bus.ref)
            pass(env, 3_000)
            assertEquals(
                "with an empty list the chosen song is ours",
                bus.ref,
                env.listenSource.session!!
                    .song.card.ref,
            )
            assertEquals(bus.ref, env.player.ref)
        }

    @Test
    fun `a song started in Flove is for both`() =
        together { env ->
            listening(env)
            pass(env, 5_000)
            env.playback.play(bus)
            pass(env, 3_000)
            assertEquals(
                bus.ref,
                env.listenSource.session!!
                    .song.card.ref,
            )
            assertNull("the ordinary mini player stays away", env.playback.state.value.song)
        }

    @Test
    fun `a call stops only my side, and afterwards I am back at the right place`() =
        together { env ->
            listening(env)
            pass(env, 5_000)
            env.soundTaken = true
            env.spotify.pause()
            pass(env, 20_000)
            assertTrue(env.listenSource.session!!.playing)
            assertTrue(env.inStep.state.value.held)
            env.spotify.resume()
            pass(env, 3_000)
            assertFalse(env.inStep.state.value.held)
            assertEquals(env.should.toDouble(), env.at.toDouble(), 100.0)
        }

    @Test
    fun `the end of a song brings the next one, and after the last it is quiet`() =
        together { env ->
            listening(env)
            pass(env, 2_000)
            env.listen.seekTo(195_000)
            pass(env, 8_000)
            assertEquals(sunday.ref, env.player.ref)
            env.listen.seekTo(195_000)
            pass(env, 8_000)
            assertFalse(env.player.playing)
            assertEquals("once per song", 2, env.listenSource.asked.count { it == "next" })
        }

    @Test
    fun `20 seconds without a connection change nothing, and the news is fetched afterwards`() =
        together { env ->
            listening(env)
            pass(env, 2_000)
            env.listenSource.error = IOException("no route")
            env.listen.pause()
            assertTrue(env.listen.offline.value)
            pass(env, 20_000)
            env.listenSource.error = null
            env.partner { it.copy(positionMs = 100_000, changedAt = env.listenSource.now()) }
            pass(env, 2_000)
            assertFalse(env.listen.offline.value)
            assertTrue(env.player.playing)
            assertEquals(env.should.toDouble(), env.at.toDouble(), 100.0)
        }

    @Test
    fun `without Premium my phone shows it and starts nothing, but still brings the next song`() =
        together(canPlay = false) { env ->
            listening(env)
            assertTrue(env.spotify.played.isEmpty())
            assertEquals(PlayResult.OpenIt, env.inStep.state.value.problem)
            env.listen.startAnyway()
            env.listen.seekTo(199_000)
            pass(env, 2_000)
            assertEquals(
                sunday.ref,
                env.listenSource.session!!
                    .song.card.ref,
            )
        }

    @Test
    fun `a minute behind other apps is leaving, and the music plays on`() =
        together { env ->
            listening(env)
            pass(env, 3_000)
            env.foreground.state.value = false
            pass(env, 50_000)
            assertEquals(ListenState.On, env.listenSource.session!!.state)
            pass(env, 11_000)
            assertEquals(ListenState.Over, env.listenSource.session!!.state)
            assertEquals("the room is closed", 0, env.listenRoom.open)
        }

    @Test
    fun `my partner leaves, and Spotify is left alone`() =
        together { env ->
            listening(env)
            pass(env, 3_000)
            env.partner { it.copy(state = ListenState.Over, endedBy = PARTNER.id, endedAt = env.listenSource.now()) }
            pass(env, 1_000)
            assertFalse(env.listen.listening.value)
            assertTrue(env.player.playing)
        }

    @Test
    fun `an open page keeps me there, and hearts fly both ways`() =
        together { env ->
            env.listen.invite(ferry)
            assertEquals("no page, no room", 0, env.listenRoom.open)
            val page = backgroundScope.launch { env.listen.stay() }
            val hearts = mutableListOf<Unit>()
            backgroundScope.launch { env.listen.hearts.collect { hearts += it } }
            pass(env, 61_000)
            assertEquals(3, env.listenSource.looks - 1)
            env.listenRoom.incoming.tryEmit(ListenSignal.Heart)
            env.listen.sendHeart()
            assertEquals(1, hearts.size)
            assertEquals(listOf(ListenSignal.Heart), env.listenRoom.sent)
            page.cancel()
            pass(env, 100)
            assertEquals(0, env.listenRoom.open)
            assertEquals(
                "the invitation waits on",
                ListenState.Invited,
                env.listen.state.value!!
                    .state,
            )
        }

    @Test
    fun `an invitation asks for me until it runs out`() =
        together { env ->
            val asks = mutableListOf<String?>()
            backgroundScope.launch { env.listen.asksMe.collect { asks += it } }
            env.listenSource.session =
                ListenSession(
                    "s1",
                    ListenState.Invited,
                    PARTNER.id,
                    env.listenSource.now(),
                    listenSong(ferry, PARTNER.id),
                    changedAt = env.listenSource.now(),
                )
            env.listen.refresh()
            pass(env, 1_000)
            assertEquals("s1", asks.last())
            pass(env, Duration.ofMinutes(16).toMillis())
            assertEquals(null, asks.last())
        }

    @Test
    fun `an answer that was overtaken doesn't count`() {
        val now = Instant.parse("2026-12-24T20:00:00Z")
        val new = ListenSession("s", ListenState.On, "p", now, listenSong(ferry, "p"), changedAt = now, seq = 5)
        assertEquals(new, new.orNewer(new.copy(seq = 4, playing = true)))
        assertEquals("t", new.orNewer(new.copy(id = "t", seq = 1)).id)
    }

    private companion object {
        const val STEP = 50L
    }
}
