package com.hypergrapher.flove.feature.music

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.music.ChosenSong
import com.hypergrapher.flove.core.model.music.FoundSong
import com.hypergrapher.flove.core.model.music.SongPick
import com.hypergrapher.flove.core.model.music.SongSearch
import com.hypergrapher.flove.core.model.music.SongSearchState
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.testing.FakeCurrentSong
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

/** The search, the second search and what a tap on a song hands over. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class SongPickerViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val ferry = FoundSong(Tune.Ferry.ref, Tune.Ferry.track)
    private val bus = FoundSong(Tune.Bus.ref, Tune.Bus.track)
    private val video = FoundSong(Tune.Kitchen.ref, Tune.Kitchen.track)

    private fun test(body: suspend TestScope.(FeatureEnv, SongPickerViewModel) -> Unit) =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = FeatureEnv(context, backgroundScope)
            env.songsSource.catalogue[SongService.Spotify] = SongSearch(SongSearchState.Ok, listOf(ferry), more = true)
            env.songsSource.catalogue[SongService.YouTube] = SongSearch(SongSearchState.Ok, listOf(video))
            val vm = SongPickerViewModel(env.songs, env.spotifyAccount, FakeCurrentSong(), env.clock)
            backgroundScope.launch { vm.state.collect {} }
            try {
                body(env, vm)
            } finally {
                vm.viewModelScope.cancel()
            }
        }

    @Test
    fun typingAsksOnceAndOnlyFromTwoLetters() =
        test { env, vm ->
            vm.start(PickerStep.Search)
            listOf("s", "sl", "slo", "slow", "slow ").forEach(vm::type)
            assertEquals(
                listOf(ferry),
                vm.state
                    .first { it.spotify.answer != null }
                    .spotify.results,
            )
            assertEquals(1, env.songsSource.searched.size)
            vm.type("s")
            assertNull(
                vm.state
                    .first { it.query == "s" }
                    .spotify.answer,
            )
        }

    @Test
    fun theNextPageComesBelowWithoutDoubles() =
        test { env, vm ->
            vm.start(PickerStep.Search)
            vm.type("slow")
            vm.state.first { it.spotify.answer != null }
            env.songsSource.catalogue[SongService.Spotify] = SongSearch(SongSearchState.Ok, listOf(ferry, bus))
            vm.showMore()
            val all = vm.state.first { it.spotify.results.size > 1 }.spotify
            assertEquals(listOf(ferry, bus), all.results)
            assertEquals(false, all.answer?.more)
        }

    @Test
    fun youTubeIsAskedByATapAndANewWordPutsItsSongsAway() =
        test { env, vm ->
            vm.start(PickerStep.Search)
            vm.type("slow")
            assertNull(vm.state.first { it.spotify.answer != null }.youtube)
            vm.searchYouTube()
            assertEquals(
                listOf(video),
                vm.state
                    .first { it.youtube?.answer != null }
                    .youtube
                    ?.results,
            )
            assertEquals(2, env.songsSource.searched.size)
            vm.type("slower")
            assertNull(vm.state.first { it.query == "slower" }.youtube)
        }

    @Test
    fun aTapHandsTheSongOverWithItsNameWhenTheServerDoesNotKnowIt() =
        test { env, vm ->
            env.songsSource.tracks[ferry.ref] = ferry.track
            var got: ChosenSong? = null
            vm.choose(ferry) { got = it }
            vm.state.first { got != null }
            assertEquals(SongPick.New(ferry.ref), got?.pick)

            env.songsSource.resolveError = IOException("no route")
            got = null
            vm.choose(bus) { got = it }
            vm.state.first { got != null }
            assertEquals(SongPick.New(bus.ref, Tune.Bus.title, Tune.Bus.artist), got?.pick)
        }

    @Test
    fun aLinkWithoutANameAsksForOneAndSomethingElseIsRefused() =
        test { _, vm ->
            vm.start(PickerStep.Link)
            var got: ChosenSong? = null
            vm.openLink("https://example.com/song") { got = it }
            assertEquals(LinkError.NoSong, vm.state.first { it.linkError != null }.linkError)
            vm.openLink(Tune.Ferry.ref.url) { got = it }
            vm.state.first { it.unnamed != null }
            assertNull(got)
            vm.nameLink(" ", "") { got = it }
            assertNull(got)
            vm.nameLink("Slow Ferry", "") { got = it }
            assertEquals(SongPick.New(Tune.Ferry.ref, "Slow Ferry"), got?.pick)
        }

    @Test
    fun ourSongsAreFoundByAnyOfTheirWords() =
        test { env, vm ->
            env.songsSource.songs += SongFixtures.all
            env.songs.refresh()
            vm.start(PickerStep.Ours)
            vm.filterOurs("northlight bus")
            val found = vm.state.first { it.oursQuery.isNotEmpty() && it.ours.isNotEmpty() }
            assertEquals(listOf(Tune.Bus.name), found.ours.map { it.id })
            assertTrue(found.oursCount > 1)
            var got: ChosenSong? = null
            vm.chooseOurs(found.ours.single()) { got = it }
            assertEquals(SongPick.Ours(Tune.Bus.name), got?.pick)
        }
}
