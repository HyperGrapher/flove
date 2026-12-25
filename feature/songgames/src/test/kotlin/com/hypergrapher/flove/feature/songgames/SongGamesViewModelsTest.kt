package com.hypergrapher.flove.feature.songgames

import android.content.Context
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.data.HumRecorder
import com.hypergrapher.flove.core.data.HumRecording
import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.HumWeek
import com.hypergrapher.flove.core.model.music.RoundStage
import com.hypergrapher.flove.core.model.music.RoundStatus
import com.hypergrapher.flove.core.model.music.RoundVerdict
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
import java.time.Instant
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds

/** Humming, sending and guessing on fakes and an in-memory Room. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class SongGamesViewModelsTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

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

    private fun round(
        id: String,
        mine: Boolean = false,
    ) = GuessRound(
        id = id,
        sender = if (mine) TEST_ME.id else TEST_PARTNER.id,
        guesser = if (mine) TEST_PARTNER.id else TEST_ME.id,
        status = RoundStatus.Sent,
        path = "couple1/hums/$id.m4a",
        durationMs = 4_000,
        peaks = listOf(10, 60, 100),
        hint = "socks",
        title = "Second Sunday",
        sentAt = Instant.parse("2026-12-20T18:00:00Z"),
    )

    private suspend fun TestScope.guess(
        env: FeatureEnv,
        round: GuessRound,
    ): GuessViewModel {
        env.roundsSource.rounds += round
        val vm = GuessViewModel(env.rounds, env.humPlayer, env.clipPlayer, env.secretSongs, env.gamePeople)
        watch(vm.state)
        vm.start(round.id)
        vm.state.first { it.round != null && it.people.myId.isNotEmpty() }
        return vm
    }

    private suspend fun TestScope.recorder(env: FeatureEnv): HumRecordViewModel {
        val vm =
            HumRecordViewModel(
                HumRecorder(context, env.microphone),
                env.humPlayer,
                env.humUploads,
                env.rounds,
                env.gamePeople,
            )
        watch(vm.state)
        vm.start(null, null)
        vm.state.first { it.week != null }
        return vm
    }

    private suspend fun HumRecordViewModel.hum() {
        record()
        state.first { it.recording is HumRecording.Running }
        SystemClock.setCurrentTimeMillis(SystemClock.uptimeMillis() + 4_000)
        stop()
        state.first { it.recording is HumRecording.Done }
    }

    @Test
    fun aRightGuessIsCelebratedAndTheTitleComesOnlyThen() =
        test { env ->
            val vm = guess(env, round("r1"))
            assertNull(
                vm.state.value.round
                    ?.title,
            )
            vm.openHint()
            assertEquals(
                "socks",
                vm.state
                    .first { it.round?.hint != null && it.busy == null }
                    .round
                    ?.hint,
            )
            vm.type("second sunday")
            vm.guess()
            val done = vm.state.first { it.stage == RoundStage.Result && it.busy == null }
            assertTrue(done.justGuessed)
            assertEquals("Second Sunday", done.round?.title)
        }

    @Test
    fun aNearGuessWaitsForTheHummer() =
        test { env ->
            val vm = guess(env, round("r1"))
            vm.type("sunday")
            vm.guess()
            assertFalse(vm.state.first { it.stage == RoundStage.Asked && it.busy == null }.justGuessed)
        }

    @Test
    fun offlineTheGuessStaysInTheField() =
        test { env ->
            val vm = guess(env, round("r1"))
            vm.type("sunday")
            env.roundsSource.error = IOException("offline")
            vm.guess()
            val still = vm.state.first { it.notice != null }
            assertEquals(GuessNotice.Offline, still.notice)
            assertEquals("sunday", still.guess)
            assertEquals(RoundStage.Guess, still.stage)
        }

    @Test
    fun iSayWhetherTheGuessCountsAndCanTakeMyVoiceBack() =
        test { env ->
            val vm = guess(env, round("r1", mine = true).copy(status = RoundStatus.Guessed, guess = "sunday"))
            assertEquals(RoundStage.Judge, vm.state.value.stage)
            vm.judge(RoundVerdict.Close)
            assertEquals(
                RoundVerdict.Close,
                vm.state
                    .first { it.stage == RoundStage.Result && it.busy == null }
                    .round
                    ?.verdict,
            )
            var closed = false
            vm.delete { closed = true }
            vm.state.first { it.gone }
            assertTrue(closed)
        }

    @Test
    fun aHumIsRecordedNamedAndSent() =
        test { env ->
            val vm = recorder(env)
            vm.hum()
            assertFalse(vm.state.value.canSend)
            vm.type { it.copy(title = " Second Sunday ", hint = "  ") }
            vm.state.first { it.canSend }
            var sent = false
            vm.send { sent = true }
            val waiting = env.humUploads.pending.first { it.isNotEmpty() }
            vm.state.first { !it.words.sending }
            assertTrue(sent)
            assertEquals("Second Sunday", waiting.single().draft.title)
            assertNull(waiting.single().draft.hint)
        }

    @Test
    fun nothingRecordsWithoutThePage() =
        test { env ->
            val vm = recorder(env)
            vm.record()
            vm.state.first { it.recording is HumRecording.Running }
            vm.onStop()
            assertFalse(env.microphone.running)
        }

    @Test
    fun aFullWeekEndsTheSending() =
        test { env ->
            env.roundsSource.week = HumWeek(used = 3, limit = 3, nextMonday = LocalDate.of(2026, 12, 28))
            val vm = recorder(env)
            vm.hum()
            vm.type { it.copy(title = "Second Sunday") }
            assertFalse(vm.state.first { it.words.title.isNotEmpty() }.canSend)
        }

    @Test
    fun whatWaitsForMeStandsOnTop() =
        test { env ->
            env.roundsSource.rounds += round("r1")
            env.roundsSource.rounds += round("r2", mine = true)
            val vm = HumViewModel(env.rounds, env.humUploads, env.gamePeople)
            watch(vm.state)
            vm.onStart()
            val state = vm.state.first { it.rounds.size == 2 && it.people.myId.isNotEmpty() }
            assertEquals(listOf("r1"), state.waiting.map { it.id })
            assertEquals(listOf("r2"), state.others.map { it.id })
        }
}
