package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.model.music.FoundSong
import com.hypergrapher.flove.core.model.music.Listening
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.PlaybackRules
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyLink
import com.hypergrapher.flove.core.model.music.SpotifyProblem
import com.hypergrapher.flove.core.model.music.SpotifyVersion
import com.hypergrapher.flove.core.model.music.Track
import com.hypergrapher.flove.core.testing.FixedClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private fun tune(
    letter: Char,
    service: SongService = SongService.Spotify,
) = SongRef(service, letter.toString().repeat(if (service == SongService.Spotify) 22 else 11)).let {
    PlayableSong(it, track = Track(it.id), songId = letter.toString())
}

/** Somebody asked already: Spotify doesn't have it. */
private val videoWithoutMatch =
    tune('y', SongService.YouTube).let { it.copy(track = it.track?.copy(matchedAt = FixedClock.instant)) }

/** M21B: Spotify as the player, with a remote that only pretends (docs/design/14-music.md 5.6 and 5.8). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackControllerTest {
    private fun player(
        on: Boolean = true,
        block: suspend DataTestEnv.() -> Unit,
    ) = runTest(UnconfinedTestDispatcher()) {
        val env = DataTestEnv(backgroundScope)
        env.preferences.setSpotifyConnected(on)
        env.foreground.state.value = true
        env.playback
        env.block()
    }

    @Test
    fun `no page of Spotify opens without a tap, and one yes is enough`() =
        player(on = false) {
            assertTrue("the switch is off", spotify.asked.isEmpty())
            assertEquals(PlayResult.ConnectFirst, playback.play(tune('a')))
            assertTrue(spotify.asked.isEmpty())
            assertNull(playback.connect())
            assertEquals(listOf(true), spotify.asked)
            assertTrue(preferences.spotifyConnected.first())
            assertEquals(listOf<Boolean?>(true), songsSource.abilities)
            assertEquals(PlayResult.Started, playback.play(tune('a')))
            assertEquals("still connected", listOf(true), spotify.asked)
        }

    @Test
    fun `listening along starts where the song is for my partner, unless it is over`() =
        player {
            val song = tune('a').track!!.copy(durationMs = 200_000)
            val listening = Listening(FoundSong(tune('a').ref, song), true, 60_000, clock.now().minusSeconds(10))
            assertEquals(PlayResult.Started, playback.join(listening))
            assertEquals(tune('a').ref, spotify.played.last())
            assertEquals(70_000, spotify.player.value!!.positionMs)
            playback.join(listening.copy(at = clock.now().minusSeconds(600)))
            assertEquals("from the start", 0, spotify.player.value!!.positionMs)
        }

    @Test
    fun `Flove hangs up when it goes to the back and connects quietly when it returns`() =
        player {
            assertEquals(listOf(false), spotify.asked)
            foreground.state.value = false
            assertEquals(SpotifyLink.Off, spotify.link.value)
            foreground.state.value = true
            assertEquals(listOf(false, false), spotify.asked)
            playback.disconnect()
            assertEquals(SpotifyLink.Off, spotify.link.value)
            assertNull("the partner's app no longer counts on it", songsSource.abilities.last())
        }

    @Test
    fun `a refusal has its reason, and a yes taken back in Spotify turns the switch off`() =
        player(on = false) {
            spotify.problem = SpotifyProblem.SignedOut
            assertEquals(SpotifyProblem.SignedOut, playback.connect())
            assertFalse(preferences.spotifyConnected.first())
            spotify.problem = null
            playback.connect()
            foreground.state.value = false
            spotify.problem = SpotifyProblem.SaidNo
            foreground.state.value = true
            assertFalse(preferences.spotifyConnected.first())
            assertEquals(PlayWay.Connect, playback.state.value.way)
        }

    @Test
    fun `each kind of phone plays its own way`() =
        player {
            assertEquals(PlayWay.Here, playback.state.value.way)
            assertEquals(PlayResult.OpenIt, playback.play(videoWithoutMatch))
            // no Spotify Premium
            foreground.state.value = false
            spotify.canPlay = false
            foreground.state.value = true
            assertEquals(PlayWay.InSpotify, playback.state.value.way)
            assertEquals(PlayResult.OpenIt, playback.play(tune('a')))
            // no Spotify at all
            foreground.state.value = false
            spotify.installed = false
            foreground.state.value = true
            assertEquals(PlayResult.OpenIt, playback.play(tune('a')))
            assertTrue(spotify.played.isEmpty())
        }

    @Test
    fun `a build without Spotify's key opens Spotify and offers no connection`() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.spotifyApp = SpotifyApp("", "")
            assertEquals(PlayResult.OpenIt, env.playback.play(tune('a')))
            assertEquals(PlayWay.InSpotify, env.playback.state.value.way)
        }

    @Test
    fun `Play all leaves out what Spotify doesn't have and keeps five songs ahead`() =
        player {
            val list = ('a'..'j').map(::tune)
            playback.playAll(list.take(2) + tune('y', SongService.YouTube) + list.drop(2))
            assertEquals(listOf(list[0].ref), spotify.played)
            assertEquals(list.subList(1, 1 + PlaybackRules.AHEAD).map { it.ref }, spotify.queue)
            assertEquals(list[1], playback.state.value.next)
            playback.next()
            assertEquals(list[1], playback.state.value.song)
            assertEquals(list.subList(2, 2 + PlaybackRules.AHEAD).map { it.ref }, spotify.queue)
        }

    @Test
    fun `a song chosen in Spotify itself takes the bar away, a closed bar comes back with the next song`() =
        player {
            playback.play(tune('a'))
            assertTrue(playback.state.value.barVisible)
            playback.closeBar()
            assertFalse(playback.state.value.barVisible)
            assertTrue("the music goes on", playback.state.value.isPlaying(tune('a').ref))
            playback.play(tune('b'))
            assertTrue(playback.state.value.barVisible)
            spotify.nowPlaying(tune('z').ref)
            assertNull(playback.state.value.song)
            assertTrue(playback.state.value.isPlaying(tune('z').ref))
        }

    @Test
    fun `right after the start Spotify may still name the old song`() =
        player {
            playback.play(tune('a'))
            // a slow answer: the start is told, the player still says what was on before
            spotify.names = { Track("Something old") }
            playback.play(tune('b'))
            assertEquals(tune('b'), playback.state.value.song)
        }

    @Test
    fun `Spotify that doesn't play says so, and what was on stays`() =
        player {
            playback.play(tune('a'))
            spotify.works = false
            assertEquals(PlayResult.Failed(SpotifyProblem.Failed), playback.play(tune('b')))
            assertEquals(tune('a'), playback.state.value.song)
        }

    @Test
    fun `the current song comes from the kit, with no switch in Spotify`() =
        player {
            spotify.nowPlaying(tune('a').ref, positionMs = 30_000)
            val signal = checkNotNull(spotify.player.value).signal()
            val current = checkNotNull(signal.current(clock.now()))
            assertTrue(current.playing)
            assertEquals(tune('a').ref, current.ref)
        }

    @Test
    fun `a song of YouTube Music plays in Spotify when Spotify has it`() =
        player {
            val video = tune('y', SongService.YouTube)
            val version = SpotifyVersion("S".repeat(22), sure = true, title = "Harbour")
            songsSource.versions[video.ref.id] = version
            assertEquals(PlayResult.Started, playback.play(video))
            assertEquals(listOf(version.ref), spotify.played)
            playback.state.first { it.isPlaying(video.ref) }
        }

    @Test
    fun `an unsure version is asked about once, and my answer stays`() =
        player {
            val video = tune('y', SongService.YouTube)
            val version = SpotifyVersion("S".repeat(22), sure = false, title = "Harbour - Live")
            songsSource.versions[video.ref.id] = version
            val asked = playback.play(video) as PlayResult.AskSame
            assertEquals(version, asked.song.track?.spotify)
            assertTrue(spotify.played.isEmpty())
            songs.setSame(asked.song, false)
            assertEquals(PlayResult.OpenIt, playback.play(video))
            songs.setSame(asked.song, true)
            assertEquals(PlayResult.Started, playback.play(video))
        }

    @Test
    fun `Spotify is not asked for a version where it could not play it`() =
        player {
            foreground.state.value = false
            spotify.canPlay = false
            foreground.state.value = true
            assertEquals(PlayResult.OpenIt, playback.play(tune('y', SongService.YouTube)))
            assertTrue(songsSource.matched.isEmpty())
        }

    @Test
    fun `my answer to the question plays Spotify's song or opens the other app`() =
        player {
            val video = tune('y', SongService.YouTube)
            val version = SpotifyVersion("S".repeat(22), sure = false, title = "Harbour - Live")
            songsSource.versions[video.ref.id] = version
            val asked = playback.play(video) as PlayResult.AskSame
            assertEquals(PlayResult.OpenIt, playback.answerSame(asked.song, false))
            assertTrue(spotify.played.isEmpty())
            assertEquals(PlayResult.Started, playback.answerSame(asked.song, true))
            assertEquals(listOf(version.ref), spotify.played)
        }

    @Test
    fun `a letter's song starts by itself only where that was asked for, and never over anything`() =
        player {
            val song = tune('l')
            assertFalse("off by default", playback.startWithMoment(song))
            songs.setPlayWithMoments(true)
            soundAllowed = false
            assertFalse("on silent, over music, with TalkBack", playback.startWithMoment(song))
            soundAllowed = true
            assertTrue(playback.startWithMoment(song))
            playback.state.first { it.isPlaying(song.ref) }
            assertFalse("something plays already", playback.startWithMoment(tune('m')))
            playback.endWithMoment(tune('m'))
            assertTrue("another page's song goes on", spotify.player.value?.playing == true)
            playback.endWithMoment(song)
            assertFalse(spotify.player.value?.playing == true)
        }
}
