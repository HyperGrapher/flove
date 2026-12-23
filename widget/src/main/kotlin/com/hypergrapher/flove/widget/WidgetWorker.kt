package com.hypergrapher.flove.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.hypergrapher.flove.core.common.FloveLog
import com.hypergrapher.flove.core.data.WidgetDataRepository
import kotlinx.coroutines.CancellationException
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Keeps the widgets true without a push: every six hours with fresh data, and at the moment something on them turns
 * (a new day, a feeling that ends) with what the phone has. When no widget is left it stops itself.
 */
class WidgetWorker(
    context: Context,
    params: WorkerParameters,
    private val repository: WidgetDataRepository,
    private val refresher: WidgetRefresher,
) : CoroutineWorker(context, params) {
    @Suppress("TooGenericExceptionCaught") // whatever went wrong: the widgets are still drawn with what is there
    override suspend fun doWork(): Result {
        if (!WidgetRefresher.anyPlaced(applicationContext)) {
            stop(applicationContext)
            return Result.success()
        }
        if (inputData.getBoolean(FETCH, false)) {
            try {
                repository.refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                FloveLog.w("widgets", "refresh failed: ${error.javaClass.simpleName}")
            }
        }
        refresher.update()
        return Result.success()
    }

    companion object {
        private const val FETCH = "fetch"
        const val PERIODIC = "widgets-periodic"
        const val TURN = "widgets-turn"
        private val EVERY = Duration.ofHours(6)

        fun keepFresh(context: Context) {
            val request =
                PeriodicWorkRequestBuilder<WidgetWorker>(EVERY)
                    .setInputData(workDataOf(FETCH to true))
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
            WorkManager
                .getInstance(context)
                .enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** Draws again at [change]; a second later, so the moment has certainly passed. */
        fun at(
            context: Context,
            change: Instant?,
            now: Instant,
        ) {
            val work = WorkManager.getInstance(context)
            if (change == null) {
                work.cancelUniqueWork(TURN)
                return
            }
            val request =
                OneTimeWorkRequestBuilder<WidgetWorker>()
                    .setInitialDelay(Duration.between(now, change).plusSeconds(1))
                    .build()
            // the job that is due calls this last, so replacing itself cuts nothing off
            work.enqueueUniqueWork(TURN, ExistingWorkPolicy.REPLACE, request)
        }

        private fun stop(context: Context) {
            val work = WorkManager.getInstance(context)
            work.cancelUniqueWork(PERIODIC)
            work.cancelUniqueWork(TURN)
        }
    }
}

@Singleton
class WidgetWorkerFactory
    @Inject
    constructor(
        private val repository: Provider<WidgetDataRepository>,
        private val refresher: Provider<WidgetRefresher>,
    ) : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters,
        ): ListenableWorker? =
            if (workerClassName == WidgetWorker::class.java.name) {
                WidgetWorker(appContext, workerParameters, repository.get(), refresher.get())
            } else {
                null
            }
    }
