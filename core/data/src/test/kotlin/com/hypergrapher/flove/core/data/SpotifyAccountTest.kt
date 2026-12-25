package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.flatMap
import com.hypergrapher.flove.core.model.music.AccountProblem
import com.hypergrapher.flove.core.model.music.FoundSong
import com.hypergrapher.flove.core.model.music.Listening
import com.hypergrapher.flove.core.model.music.MusicAccount
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyLink
import com.hypergrapher.flove.core.model.music.SpotifyPart
import com.hypergrapher.flove.core.model.music.SpotifyPlayer
import com.hypergrapher.flove.core.model.music.Track
import com.hypergrapher.flove.core.network.AccountState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
import java.io.IOException
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Base64

/** M21F: signing in, the switches, and who is asked how often (docs/design/14-music.md 7). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class SpotifyAccountTest {
    private val song = FoundSong(SongRef(SongService.Spotify, "a".repeat(22)), Track("Tide", durationMs = 200_000))

    private fun account(
        account: MusicAccount = MusicAccount(),
        block: suspend DataTestEnv.(TestScope) -> Unit,
    ) = runTest(UnconfinedTestDispatcher()) {
        val env = DataTestEnv(backgroundScope)
        env.songsSource.parts = setOf(SpotifyAccountRepository.PART)
        env.musicAccounts.account = account
        env.spotifyAccount.refresh()
        env.block(this)
    }

    private fun words(page: String) =
        page.substringAfter('?').split('&').associate {
            it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8")
        }

    private val connected =
        MusicAccount(connected = true, works = true, scopes = SpotifyPart.entries.flatMap { it.scopes }.toSet())

    @Test
    fun `the page of Spotify asks for the new part and what was allowed before, and proves who asked`() =
        account(connected.copy(scopes = SpotifyPart.Recent.scopes.toSet())) {
            val page = spotifyAccount.signInPage(SpotifyPart.Now)
            assertTrue(page.startsWith("https://accounts.spotify.com/authorize?"))
            val asked = words(page)
            val ask = preferences.spotifyAsk.first()!!
            assertEquals("user-read-currently-playing user-read-recently-played", asked["scope"])
            assertEquals("flove-spotify://account", asked["redirect_uri"])
            assertEquals("S256", asked["code_challenge_method"])
            assertEquals(ask.state, asked["state"])
            assertTrue(Regex("[A-Za-z0-9_-]{43,128}").matches(ask.verifier))
            val hash = MessageDigest.getInstance("SHA-256").digest(ask.verifier.toByteArray())
            assertEquals(Base64.getUrlEncoder().withoutPadding().encodeToString(hash), asked["code_challenge"])
            assertFalse("the verifier stays on the phone", ask.verifier in page)
        }

    @Test
    fun `the answer connects and turns on what it was for`() =
        account {
            spotifyAccount.signInPage(SpotifyPart.Now)
            val ask = preferences.spotifyAsk.first()!!
            spotifyAccount.answer(ask.state, "code", null).join()
            assertEquals(Triple("code", ask.verifier, "flove-spotify://account"), musicAccounts.connected.single())
            assertTrue(spotifyAccount.account.value!!.showNow)
            assertEquals(AccountWork(part = SpotifyPart.Now), spotifyAccount.work.value)
            // the same address opened once more
            spotifyAccount.answer(ask.state, "code", null).join()
            assertEquals(1, musicAccounts.connected.size)
        }

    @Test
    fun `an answer nobody asked for, or one that comes too late, does nothing`() =
        account {
            spotifyAccount.answer("made up", "code", null).join()
            spotifyAccount.signInPage(SpotifyPart.Now)
            spotifyAccount.answer("made up", "code", null).join()
            spotifyAccount.answer(null, "code", null).join()
            assertNotNull("the real answer may still come", preferences.spotifyAsk.first())
            val ask = preferences.spotifyAsk.first()!!
            preferences.setSpotifyAsk(ask.copy(atMs = clock.now().minusSeconds(3600).toEpochMilli()))
            spotifyAccount.answer(ask.state, "code", null).join()
            assertTrue(musicAccounts.connected.isEmpty())
        }

    @Test
    fun `every no has its own reason, and no switch moves`() =
        account {
            suspend fun problemAfter(
                code: String?,
                error: String?,
            ): AccountProblem? {
                spotifyAccount.signInPage(SpotifyPart.Now)
                spotifyAccount.answer(preferences.spotifyAsk.first()!!.state, code, error).join()
                return spotifyAccount.work.value.problem
            }
            assertEquals(AccountProblem.SaidNo, problemAfter(null, "access_denied"))
            assertEquals(AccountProblem.Failed, problemAfter(null, "server_error"))
            musicAccounts.state = AccountState.NotListed
            assertEquals(AccountProblem.NotListed, problemAfter("code", null))
            musicAccounts.state = AccountState.Again
            assertEquals(AccountProblem.Again, problemAfter("code", null))
            musicAccounts.error = IOException("no route")
            assertEquals(AccountProblem.Offline, problemAfter("code", null))
            assertFalse(musicAccounts.account.showNow)
        }

    @Test
    fun `connecting again keeps the choices, and the playlist is made after the yes`() =
        account(connected.copy(works = false, again = true, showNow = true)) {
            spotifyAccount.signInPage(null)
            spotifyAccount.answer(preferences.spotifyAsk.first()!!.state, "code", null).join()
            assertTrue(spotifyAccount.account.value!!.works && spotifyAccount.account.value!!.showNow)
            musicAccounts.allowed = SpotifyPart.Playlist.scopes.toSet()
            spotifyAccount.signInPage(SpotifyPart.Playlist)
            spotifyAccount.answer(preferences.spotifyAsk.first()!!.state, "code", null).join()
            assertEquals(
                2,
                spotifyAccount.account.value!!
                    .playlist!!
                    .songs,
            )
        }

    @Test
    fun `Spotify is asked every 30 seconds, only while somebody looks and only if my partner shows it`() =
        account(MusicAccount(partnerShowsNow = true)) { test ->
            musicAccounts.theirs = Listening(song, true, 5_000, clock.now())
            assertTrue("nobody looks", musicAccounts.looks.isEmpty())
            val home = test.backgroundScope.launch { spotifyAccount.partnerNow.collect {} }
            assertEquals(song, spotifyAccount.partnerNow.value!!.song)
            test.testScheduler.advanceTimeBy(61_000)
            assertEquals(3, musicAccounts.looks.size)
            // no answer: the last one stays
            musicAccounts.state = AccountState.Unavailable
            test.testScheduler.advanceTimeBy(30_000)
            assertNotNull(spotifyAccount.partnerNow.value)
            home.cancel()
            test.testScheduler.advanceTimeBy(300_000)
            assertEquals("Home is left", 4, musicAccounts.looks.size)
            musicAccounts.account = MusicAccount(partnerShowsNow = false)
            spotifyAccount.refresh()
            test.backgroundScope.launch { spotifyAccount.partnerNow.collect {} }
            assertNull(spotifyAccount.partnerNow.value)
            assertEquals(4, musicAccounts.looks.size)
        }

    @Test
    fun `a song one of us is guessing is not named`() =
        account(MusicAccount(partnerShowsNow = true)) { test ->
            musicAccounts.theirs = Listening(song, true, 5_000, clock.now())
            secretSongs.hide("round", song.ref)
            test.backgroundScope.launch { spotifyAccount.partnerNow.collect {} }
            assertNull(spotifyAccount.partnerNow.value)
            secretSongs.reveal("round")
            assertNotNull(spotifyAccount.partnerNow.value)
        }

    @Test
    fun `another device counts only while this phone is quiet`() =
        account(connected) {
            val there = FoundSong(SongRef(SongService.Spotify, "b".repeat(22)), Track("Bus", durationMs = 200_000))
            musicAccounts.mine = Listening(there, true, 1_000, clock.now())
            spotify.link.value = SpotifyLink.Connected(canPlay = true)
            val phone = SpotifyCurrentSong(spotify, SpotifyBroadcast(context), secretSongs)
            val anywhere = SongAnywhere(phone, spotifyAccount, secretSongs, clock)
            val now = anywhere.signals.first { it.elsewhere != null }.current(clock.now())!!
            assertEquals(there.ref, now.ref)
            assertTrue(now.playing && now.elsewhere)
            spotify.player.value = SpotifyPlayer(song.ref, "Tide", null, 200_000, 0, clock.now(), playing = true)
            assertEquals(
                song.ref,
                anywhere.signals
                    .first { it.song != null }
                    .current(clock.now())!!
                    .ref,
            )
        }

    @Test
    fun `without the server's part or the build's key nothing is asked`() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.spotifyApp = SpotifyApp("", "flove-spotify://callback")
            env.songsSource.parts = setOf(SpotifyAccountRepository.PART)
            env.spotifyAccount.refresh()
            assertFalse(env.spotifyAccount.available.first())
            assertNull(env.spotifyAccount.account.value)
            assertNull(env.spotifyAccount.recent())
        }
}
