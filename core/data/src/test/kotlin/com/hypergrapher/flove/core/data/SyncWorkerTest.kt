package com.hypergrapher.flove.core.data

import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.hypergrapher.flove.core.model.SessionState
import kotlinx.coroutines.async
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** M18: a push to a closed app starts the process, loads the session, fetches and redraws the widgets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SyncWorkerTest {
    private var fetched = 0
    private var drawn = 0
    private var error: Exception? = null

    private fun worker(env: DataTestEnv): SyncWorker {
        val actions =
            mapOf(
                "mood_set" to
                    SyncAction {
                        error?.let { throw it }
                        fetched++
                    },
            )
        val factory =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: android.content.Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker =
                    SyncWorker(
                        appContext,
                        workerParameters,
                        SyncDispatcher(actions, env.couples, env.feed),
                        env.session,
                        setOf(WidgetUpdater { drawn++ }),
                    )
            }
        return TestListenableWorkerBuilder<SyncWorker>(env.context, workDataOf(SyncWorker.KEY_TYPE to "mood_set"))
            .setWorkerFactory(factory)
            .build()
    }

    @Test
    fun `a cold start waits for the session and then draws the widgets`() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            env.auth.state.value = SessionState.Unknown
            val result = async { worker(env).doWork() }
            assertEquals(0, drawn)
            env.auth.state.value = SessionState.SignedIn(ME.id)
            assertEquals(ListenableWorker.Result.success(), result.await())
            assertEquals(1, fetched)
            assertEquals(1, drawn)
        }

    @Test
    fun `signed out there is nothing to fetch`() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope, signedIn = false)
            assertEquals(ListenableWorker.Result.success(), worker(env).doWork())
            assertEquals(0, fetched)
            assertEquals(0, drawn)
        }

    @Test
    fun `a failed fetch is tried again`() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            error = IOException()
            assertEquals(ListenableWorker.Result.retry(), worker(env).doWork())
        }
}
