package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.testing.FakeMemoryUploadQueue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Review M11 M1 (recovery of staged photos, "Try again") and H1 (the upload work survives a foreground failure). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class MemoryUploadsTest {
    private fun stage(
        env: DataTestEnv,
        memoryId: String,
        name: String = "001",
    ): File =
        memoryUploadDir(env.context, memoryId)
            .apply { mkdirs() }
            .let { File(it, "$name.$STAGED_EXTENSION").apply { writeText("photo") } }

    private fun queue(env: DataTestEnv): FakeMemoryUploadQueue = env.uploadQueue

    @Test
    fun aFolderLeftByAFailedWorkIsQueuedAgainAtStart() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            val id = env.memoriesSource.create("Lake day", null, null, null)
            env.memories.refresh()
            stage(env, id)

            env.uploads.recover()

            assertEquals(listOf(FakeMemoryUploadQueue.Queued(id, "couple1", behindRunning = false)), queue(env).queued)
            assertTrue(memoryUploadDir(env.context, id).exists())
        }

    @Test
    fun aMemoryOnlyTheServerKnowsIsFoundByOneFetchBeforeItsFolderIsJudged() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            val id = env.memoriesSource.create("New on the server", null, null, null)
            stage(env, id)

            env.uploads.recover()

            assertEquals(listOf(id), queue(env).queued.map { it.memoryId })
        }

    @Test
    fun theFolderOfAMemoryThatIsGoneIsDeletedAndNothingIsQueued() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            env.memories.refresh()
            val folder = stage(env, "deleted-memory").parentFile!!

            env.uploads.recover()

            assertTrue(queue(env).queued.isEmpty())
            assertFalse(folder.exists())
        }

    @Test
    fun aFolderIsKeptWhenTheListCannotBeFetched() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            val folder = stage(env, "unknown-yet").parentFile!!
            env.memoriesSource.error = java.io.IOException("offline")

            env.uploads.recover()

            assertTrue("offline must never cost a photo", folder.exists())
            assertTrue(queue(env).queued.isEmpty())
        }

    @Test
    fun photosThatWaitWithoutAnyWorkMakeTheUploadStalledAndTryAgainQueuesIt() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            val id = env.memoriesSource.create("Stalled", null, null, null)
            stage(env, id)

            assertTrue(env.uploads.stalled(id).first())
            env.uploads.retry(id)
            assertEquals(listOf(false), queue(env).queued.map { it.behindRunning })

            queue(env).running.value = mapOf(id to MemoryUploadProgress(0, 1))
            assertFalse("a queued work is not stalled", env.uploads.stalled(id).first())
        }

    @Test
    fun signOutCancelsTheWorkAndRemovesTheStagedFiles() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val folder = stage(env, "m1").parentFile!!

            env.uploads.onUserGone()

            assertEquals(1, queue(env).cancelAllCalls)
            assertFalse(folder.exists())
        }

    // H1: the foreground notification is a nicety, never the end of an upload.

    @Test
    fun aForegroundStartThatThrowsDoesNotCancelTheUpload() =
        runTest {
            var promoted = false
            val verdict =
                runUploadWork(
                    attempt = 0,
                    foregroundAfterMs = 5_000,
                    promote = { _, _ ->
                        promoted = true
                        error("ForegroundServiceStartNotAllowedException")
                    },
                ) { report ->
                    report(1, 2)
                    kotlinx.coroutines.delay(20_000)
                    report(2, 2)
                    Outcome.Success(0)
                }

            assertTrue("the promotion was tried after five seconds", promoted)
            assertEquals(UploadResult.Success, verdict.result)
            assertEquals(20_000, currentTime)
        }

    @Test
    fun anUnexpectedExceptionRetriesUntilTheAttemptsRunOut() =
        runTest {
            val boom: suspend (suspend (Int, Int) -> Unit) -> Outcome<Int> = { throw IllegalStateException("disk") }

            assertEquals(UploadResult.Retry, runUploadWork(0, promote = { _, _ -> }, upload = boom).result)
            assertEquals(UploadResult.Failure, runUploadWork(8, promote = { _, _ -> }, upload = boom).result)
        }

    @Test
    fun cancellationIsNotSwallowed() =
        runTest {
            val cancelled: suspend (
                suspend (Int, Int) -> Unit,
            ) -> Outcome<Int> = { throw CancellationException("stopped") }

            val result = runCatching { runUploadWork(0, promote = { _, _ -> }, upload = cancelled) }

            assertTrue(result.exceptionOrNull() is CancellationException)
        }
}
