package com.hypergrapher.flove.feature.music

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.data.ServerClock
import com.hypergrapher.flove.core.model.music.ListenState
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import com.hypergrapher.flove.core.testing.TEST_ME
import com.hypergrapher.flove.core.testing.TEST_PARTNER
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.seconds

/** The buttons of "Listen together", on fakes. What the two phones do about it is in ListenTogetherTest. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class ListenViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val ferry = PlayableSong(Tune.Ferry.ref, track = Tune.Ferry.track)

    private fun test(body: suspend TestScope.(FeatureEnv, ListenViewModel) -> Unit) =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.couples.refresh()
            env.profiles.refreshMe()
            val people = SongPeopleSource(env.profiles, env.signedUrls)
            val vm = ListenViewModel(env.listen, env.inStep, env.songs, env.rituals, ServerClock(env.clock), people)
            val watching = backgroundScope.launch { vm.state.collect {} }
            vm.state.first { it.people.myId != null }
            try {
                body(env, vm)
            } finally {
                watching.cancel()
                vm.viewModelScope.cancel()
            }
        }

    @Test
    fun anInvitationWithOurSongsBehindItOpensThePage() =
        test { env, vm ->
            var opened = false
            vm.invite(ferry, positionMs = 42_000, fill = true) { opened = true }
            val asked = vm.state.first { it.phase == ListenPhase.Asked && opened }
            assertEquals(42_000L, asked.session?.positionMs)
            assertEquals(listOf("invite", "fill"), env.listenSource.asked)
        }

    @Test
    fun aSongThatSpotifyDoesNotHaveIsNotSent() =
        test { env, vm ->
            var opened = false
            vm.invite(PlayableSong(Tune.Kitchen.ref, track = Tune.Kitchen.track)) { opened = true }
            assertEquals(ListenTrouble.NotInSpotify, vm.state.first { it.trouble != null }.trouble)
            assertFalse(opened)
            assertTrue(env.listenSource.asked.isEmpty())
        }

    @Test
    fun anInvitationRunsOutAndNotNowIsKind() =
        test { env, _ ->
            val session =
                env.listenSource.invite(ferry, 0).copy(startedBy = TEST_ME.id, createdAt = env.clock.now())
            val people = SongPeople(TEST_ME.id)
            val early = ListenUi(people, session, now = session.createdAt.plusSeconds(899))
            assertEquals(ListenPhase.Asked, early.phase)
            assertEquals(ListenPhase.NoAnswer, early.copy(now = session.createdAt.plusSeconds(900)).phase)
            val theirs = early.copy(session = session.copy(startedBy = TEST_PARTNER.id))
            assertEquals(ListenPhase.Invited, theirs.phase)
            val declined = early.copy(session = session.copy(state = ListenState.Over, endedBy = TEST_PARTNER.id))
            assertEquals(ListenPhase.NoAnswer, declined.phase)
        }

    @Test
    fun afterwardsTheSongsAreKeptAndAHeartGoesOnce() =
        test { env, vm ->
            env.listenSource.kept = 3
            vm.keepSongs()
            assertEquals(3, vm.state.first { it.kept != null && !it.busy }.kept)
            vm.sendLastHeart()
            vm.state.first { it.heartSent }
        }
}
