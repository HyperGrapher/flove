package com.hypergrapher.flove.feature.music

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.model.music.MomentSource
import com.hypergrapher.flove.core.model.music.SongPlace
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.testing.FakeCurrentSong
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import com.hypergrapher.flove.core.testing.TEST_ME
import com.hypergrapher.flove.core.testing.TEST_PARTNER
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

/** Sharing a song, the two cards on Home and one song's page, on fakes and an in-memory Room. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class SongViewModelsTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val spotify = FakeCurrentSong()
    private val link = "https://open.spotify.com/track/${Tune.Ferry.ref.id}?si=abc"

    private fun test(body: suspend TestScope.(FeatureEnv) -> Unit) =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.couples.refresh()
            env.profiles.refreshMe()
            body(env)
        }

    /** Keeps [flow] collected like a screen does. */
    private fun TestScope.watch(flow: Flow<*>) = backgroundScope.launch { flow.collect {} }

    private suspend fun TestScope.sheet(env: FeatureEnv): ShareSongViewModel {
        val vm = ShareSongViewModel(env.songs, env.couples, SongPeopleSource(env.profiles, env.signedUrls), env.clock)
        watch(vm.state)
        vm.state.first { it.people.myId != null }
        return vm
    }

    private suspend fun TestScope.home(env: FeatureEnv): HomeSongsViewModel {
        val people = SongPeopleSource(env.profiles, env.signedUrls)
        val vm = HomeSongsViewModel(env.songs, env.couples, people, spotify, env.clock)
        watch(vm.state)
        vm.onStart()
        vm.state.first { it != null }
        return vm
    }

    private suspend fun HomeSongsViewModel.until(test: (HomeSongsUi) -> Boolean): HomeSongsUi =
        state.first { it != null && test(it) }!!

    @Test
    fun aSharedLinkBecomesTodaysSong() =
        test { env ->
            env.songsSource.tracks[Tune.Ferry.ref] = Tune.Ferry.track
            val vm = sheet(env)
            vm.start(link, subject = null, moment = false)
            val ready = vm.state.first { it.canSend }
            assertEquals(Tune.Ferry.track, ready.track)
            assertEquals(SongPlace.Today, ready.place)
            vm.setNote("  for you  ")
            var sent: SongPlace? = null
            vm.send { sent = it }
            vm.state.first { sent != null }
            val song = env.songsSource.songs.single()
            assertEquals("for you", song.note)
            assertEquals(env.songsSource.today, song.day)
            assertNull("the service knows the name", song.ownTitle)
        }

    @Test
    fun aSecondSongOfTheDayIsOfferedAsSongOfTheMoment() =
        test { env ->
            val today = env.songsSource.today
            env.songsSource.songs += SongFixtures.song(Tune.Bus, TEST_ME.id, "2026-12-16T08:00:00Z", day = today)
            val vm = sheet(env)
            vm.start(link, null, moment = false)
            assertEquals(SongPlace.Moment, vm.state.first { it.pickedToday }.place)
        }

    @Test
    fun withoutANameITypeItAndAFailedSendKeepsIt() =
        test { env ->
            env.songsSource.resolveError = IOException("no route")
            val vm = sheet(env)
            vm.start(link, subject = "Slow Ferry", moment = false)
            val typed = vm.state.first { it.needsName && it.title.isNotEmpty() }
            assertEquals("Slow Ferry", typed.title)
            env.songsSource.error = IOException("no route")
            var sent = false
            vm.send { sent = true }
            assertEquals("Slow Ferry", vm.state.first { it.error != null }.title)
            assertFalse(sent)
            env.songsSource.error = null
            vm.send { sent = true }
            vm.state.first { sent }
            assertEquals(
                "Slow Ferry",
                env.songsSource.songs
                    .single()
                    .ownTitle,
            )
        }

    @Test
    fun aPlaylistAndAnythingElseIsNotASong() =
        test { env ->
            val vm = sheet(env)
            vm.start("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M", null, moment = false)
            vm.state.first { it.step == ShareStep.Bad }
            vm.open(link)
            vm.state.first { it.step == ShareStep.Song }
        }

    @Test
    fun oneTapPutsThePlayingSongUpAndUndoBringsTheOldOneBack() =
        test { env ->
            val before = SongFixtures.moment(Tune.Bus, TEST_ME.id, "2026-12-15T20:00:00Z", note = "home soon")
            env.songsSource.moments[TEST_ME.id] = before
            env.songsSource.tracks[Tune.Bus.ref] = Tune.Bus.track
            env.songsSource.tracks[Tune.Harvest.ref] = Tune.Harvest.track
            env.clock.current = SongFixtures.now
            spotify.signals.value = SongFixtures.spotify(playing = true)
            val vm = home(env)
            vm.until { it.myMoment != null && it.current != null }
            vm.addCurrent()
            // not for Room as well: the test's clock runs ahead, and the offer to undo ends after eight seconds
            vm.until { it.added != null }
            assertEquals(MomentSource.SpotifyNow, env.songsSource.moments[TEST_ME.id]?.source)
            assertTrue("nothing lands in Our songs by itself", env.songsSource.songs.isEmpty())
            vm.undo()
            vm.until { !it.busy && env.songsSource.moments[TEST_ME.id]?.ref == Tune.Bus.ref }
            val back = env.songsSource.moments.getValue(TEST_ME.id)
            assertEquals(before.setAt, back.setAt)
            assertEquals("home soon", back.note)
        }

    @Test
    fun whenNothingPlaysTheCardSaysWhy() =
        test { env ->
            env.clock.current = SongFixtures.now
            val vm = home(env)
            vm.addCurrent()
            vm.until { it.hint == SpotifyHint.Setup }
            spotify.signals.value = SongFixtures.spotify(playing = false)
            vm.until { it.current != null }
            vm.addCurrent()
            vm.until { it.hint == SpotifyHint.Quiet }
            assertTrue(env.songsSource.moments.isEmpty())
        }

    @Test
    fun aHeartKeepsTheirMomentUnderTheirName() =
        test { env ->
            env.songsSource.moments[TEST_PARTNER.id] =
                SongFixtures.moment(Tune.Tides, TEST_PARTNER.id, "2026-12-16T12:00:00Z")
            val vm = home(env)
            vm.until { it.theirMoment != null }
            vm.keep {}
            vm.until { it.theirMoment?.kept == true }
            assertEquals(
                TEST_PARTNER.id,
                env.songsSource.songs
                    .single()
                    .sharedBy,
            )
        }

    @Test
    fun aReactionShowsAndARemovedSongClosesItsPage() =
        test { env ->
            env.songsSource.songs += SongFixtures.song(Tune.Kitchen, TEST_PARTNER.id, "2026-12-16T08:00:00Z")
            val vm = SongViewModel(env.songs, SongPeopleSource(env.profiles, env.signedUrls), env.clock)
            watch(vm.state)
            vm.start(Tune.Kitchen.name)
            vm.state.first { it.song != null }
            vm.react(SongReaction.Fire)
            vm.state.first { it.myReaction == SongReaction.Fire && !it.busy }
            env.songsSource.songs.clear()
            env.songs.refresh()
            assertTrue(vm.state.first { it.gone }.song == null)
        }

    @Test
    fun aServerLimitIsNamed() {
        assertEquals(ShareError.Limit, shareError(FloveError.LimitReached("songs")))
        assertEquals(ShareError.Failed, shareError(FloveError.NotFound))
    }
}
