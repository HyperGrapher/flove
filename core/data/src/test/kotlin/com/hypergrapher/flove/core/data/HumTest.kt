package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.HumDraft
import com.hypergrapher.flove.core.model.music.HumProblem
import com.hypergrapher.flove.core.model.music.RoundStage
import com.hypergrapher.flove.core.model.music.RoundStatus
import com.hypergrapher.flove.core.model.music.RoundVerdict
import com.hypergrapher.flove.core.network.FloveServerException
import com.hypergrapher.flove.core.testing.FixedClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import java.io.File
import java.io.IOException
import java.time.Duration

/** M21D: rounds, the way of a recording to the server, and the rules of recording and playing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class HumTest {
    private fun hums(block: suspend DataTestEnv.() -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.roundsSource.hasRecording = { it in env.storageSource.uploaded }
            env.block()
        }

    private fun fromPartner(
        id: String = "r1",
        title: String = "Second Sunday",
    ) = GuessRound(
        id = id,
        sender = PARTNER.id,
        guesser = ME.id,
        status = RoundStatus.Sent,
        path = "couple1/hums/$id.m4a",
        durationMs = 6_000,
        peaks = listOf(10, 60, 30),
        hint = "From the ferry",
        title = title,
        sentAt = FixedClock.instant,
    )

    private fun DataTestEnv.recording(): File = File(context.cacheDir, "take.m4a").apply { writeText("sound") }

    private val draft = HumDraft("h1", "Paper Lanterns", null, "Summer", 6_000, listOf(10, 60, 30))

    // --- rounds ---

    @Test
    fun `the title comes with the guess, and a hint only when it is opened`() =
        hums {
            roundsSource.rounds += fromPartner()
            rounds.refresh()
            val before =
                rounds.list
                    .first()!!
                    .rounds
                    .single()
            assertEquals(RoundStage.Guess, before.stage(ME.id))
            assertNull(before.title)
            assertNull(before.hint)
            assertTrue(before.hasHint)

            assertEquals("From the ferry", (rounds.openHint("r1") as Outcome.Success).value)
            rounds.guess("r1", "The river one")
            val after =
                rounds.list
                    .first()!!
                    .rounds
                    .single()
            assertEquals("Second Sunday" to RoundStage.Asked, after.title to after.stage(ME.id))
        }

    @Test
    fun `a second guess is refused and shows what the first one was`() =
        hums {
            roundsSource.rounds += fromPartner()
            rounds.refresh()
            // guessed on my other phone
            roundsSource.guess("r1", null)
            assertEquals(FloveError.Conflict, (rounds.guess("r1", "Second Sunday") as Outcome.Failure).error)
            assertTrue(
                rounds.list
                    .first()!!
                    .rounds
                    .single()
                    .gaveUp,
            )
        }

    @Test
    fun `taking a round back deletes the recording`() =
        hums {
            storageSource.uploaded["couple1/hums/h1.m4a"] = ByteArray(1)
            roundsSource.create(draft)
            roundsSource.send("h1")
            rounds.delete("h1")
            assertEquals(listOf("couple1/hums/h1.m4a"), storageSource.deleted)
            assertTrue(
                rounds.list
                    .first()!!
                    .rounds
                    .isEmpty(),
            )
        }

    @Test
    fun `the feed knows which rounds wait for me and which are gone`() =
        hums {
            roundsSource.rounds += fromPartner()
            roundsSource.rounds += fromPartner("r2").copy(sender = ME.id, guesser = PARTNER.id)
            rounds.refresh()
            assertEquals(RoundsFeedInfo(setOf("r1"), setOf("r1", "r2")), rounds.feedInfo.first())
        }

    // --- sending ---

    @Test
    fun `a hum is sent and leaves this phone`() =
        hums {
            assertTrue(humUploads.send(recording(), draft))
            assertEquals(listOf("h1"), humQueue.queued)
            assertEquals(
                HumProblem.None,
                humUploads.pending.value
                    .single()
                    .problem,
            )
            assertTrue(humUploads.upload("h1") is Outcome.Success)
            assertEquals(listOf("h1"), roundsSource.sent)
            assertEquals("sound", String(storageSource.uploaded.getValue("couple1/hums/h1.m4a")))
            assertTrue(humUploads.pending.value.isEmpty())
            assertEquals(
                "h1",
                rounds.list
                    .first()!!
                    .rounds
                    .single()
                    .id,
            )
        }

    @Test
    fun `an answer that got lost, twice, still makes one round`() =
        hums {
            humUploads.send(recording(), draft)
            storageSource.loseNextAnswer = true
            assertEquals(FloveError.Network, (humUploads.upload("h1") as Outcome.Failure).error)
            // the file is there now: the server refuses it a second time, and the round goes out all the same
            roundsSource.loseNextAnswer = true
            assertEquals(FloveError.Network, (humUploads.upload("h1") as Outcome.Failure).error)
            assertTrue(humUploads.upload("h1") is Outcome.Success)
            assertEquals(listOf("h1"), roundsSource.sent)
            assertTrue(humUploads.pending.value.isEmpty())
        }

    @Test
    fun `the week's limit is said, and the hum waits for another try`() =
        hums {
            roundsSource.week = roundsSource.week.copy(used = 3)
            humUploads.send(recording(), draft)
            humUploads.upload("h1")
            assertEquals(
                HumProblem.Limit,
                humUploads.pending.value
                    .single()
                    .problem,
            )
            roundsSource.week = roundsSource.week.copy(limit = null)
            humUploads.retry("h1")
            assertEquals(listOf("h1", "h1"), humQueue.queued)
            assertTrue(humUploads.upload("h1") is Outcome.Success)
        }

    @Test
    fun `without a connection it is tried again, and after the last try the page says so`() =
        hums {
            humUploads.send(recording(), draft)
            storageSource.uploadError = IOException("offline")
            humUploads.upload("h1")
            assertEquals(
                HumProblem.None,
                humUploads.pending.value
                    .single()
                    .problem,
            )
            humUploads.upload("h1", lastTry = true)
            assertEquals(
                HumProblem.Failed,
                humUploads.pending.value
                    .single()
                    .problem,
            )
        }

    @Test
    fun `a file the server refuses is no endless loop`() =
        hums {
            humUploads.send(recording(), draft)
            storageSource.uploadError = FloveServerException("INVALID:mime")
            assertTrue(humUploads.upload("h1") is Outcome.Failure)
            assertEquals(
                HumProblem.Failed,
                humUploads.pending.value
                    .single()
                    .problem,
            )
        }

    @Test
    fun `what is older than a day goes at the start of the app, and all of it with sign-out`() =
        hums {
            humUploads.send(recording(), draft)
            humQueue.queued.clear()
            humUploads.recover()
            assertEquals(listOf("h1"), humQueue.queued)
            clock.current = clock.current.plus(Duration.ofHours(25))
            humUploads.recover()
            assertTrue(humUploads.pending.value.isEmpty())
            humUploads.send(recording(), draft)
            humUploads.onUserGone()
            assertFalse(File(context.filesDir, "hums").exists())
        }

    @Test
    fun `the bot hums through this phone`() =
        hums {
            devPartner.create()
            assertTrue(devPartner.hum() is Outcome.Success)
            assertTrue("couple1/hums/bot-hum.m4a" in storageSource.uploaded)
        }

    // --- recording ---

    private fun recording(block: suspend TestScope.(HumRecorder, DataTestEnv) -> Unit) =
        runTest {
            val env = DataTestEnv(backgroundScope)
            val recorder = HumRecorder(env.context, env.microphone).apply { now = { testScheduler.currentTime } }
            block(recorder, env)
        }

    @Test
    fun `it stops by itself after ten seconds`() =
        recording { recorder, env ->
            recorder.start(backgroundScope)
            advanceTimeBy(5_000)
            val running = recorder.state.value as HumRecording.Running
            assertTrue(running.elapsedMs in 4_800..5_000)
            assertEquals(60, running.levels.last())
            advanceTimeBy(6_000)
            val done = recorder.state.value as HumRecording.Done
            assertEquals(10_000, done.durationMs)
            assertEquals(40, done.peaks.size)
            assertFalse(env.microphone.running)
        }

    @Test
    fun `a call ends it, and a slip of the finger is no hum`() =
        recording { recorder, env ->
            recorder.start(backgroundScope)
            advanceTimeBy(3_000)
            env.microphone.interrupt()
            assertEquals(3_000, (recorder.state.value as HumRecording.Done).durationMs)
            recorder.start(backgroundScope)
            advanceTimeBy(400)
            recorder.stop()
            assertEquals(HumRecording.Failed(tooShort = true), recorder.state.value)
        }

    @Test
    fun `leaving throws it away, and a taken microphone is said`() =
        recording { recorder, env ->
            recorder.start(backgroundScope)
            advanceTimeBy(3_000)
            recorder.stop()
            val file = (recorder.state.value as HumRecording.Done).file
            recorder.discard()
            assertFalse(file.exists())
            env.microphone.works = false
            recorder.start(backgroundScope)
            assertEquals(HumRecording.Failed(tooShort = false), recorder.state.value)
        }

    // --- playing ---

    @Test
    fun `one hum plays at a time, moves its drawing and ends`() =
        runTest {
            val env = DataTestEnv(backgroundScope)
            listOf("a", "b").forEach { env.storageSource.uploaded[it] = ByteArray(1) }
            val player = env.humPlayer
            player.toggle("r1", "a")
            runCurrent()
            assertTrue(player.state.value.loading)
            env.humSpeaker.events!!.onStarted(6_000)
            env.humSpeaker.at = 3_000
            advanceTimeBy(100)
            assertEquals(0.5f, player.state.value.progress)

            val first = env.humSpeaker.events!!
            player.toggle("r2", "b")
            runCurrent()
            first.onEnded()
            assertEquals("r2", player.state.value.id)
            player.toggle("r2", "b")
            assertEquals(HumPlayback(), player.state.value)
            assertEquals(2, env.humSpeaker.played.size)
        }

    @Test
    fun `a recording that is gone says so`() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.humPlayer.toggle("r1", "gone")
            assertEquals(HumPlayback("r1", failed = true), env.humPlayer.state.value)
        }

    @Test
    fun `the partner hears when a verdict is given`() =
        hums {
            roundsSource.rounds +=
                fromPartner().copy(sender = ME.id, guesser = PARTNER.id, status = RoundStatus.Guessed)
            rounds.refresh()
            rounds.judge("r1", RoundVerdict.Close)
            val round =
                rounds.list
                    .first()!!
                    .rounds
                    .single()
            assertEquals(RoundStage.Result to RoundVerdict.Close, round.stage(ME.id) to round.verdict)
        }
}
