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
import com.hypergrapher.flove.core.data.WidgetRefresh
import com.hypergrapher.flove.core.data.WidgetUpdater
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
    private val drawing: WidgetUpdater = refresher,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!WidgetRefresher.anyPlaced(applicationContext)) {
            refresher.removed()
            return Result.success()
        }
        // only the run that fetches is tried again; the one-time draw shows what the phone has
        val failed = inputData.getBoolean(FETCH, false) && !fetched()
        draw()
        return if (failed) Result.retry() else Result.success()
    }

    @Suppress("TooGenericExceptionCaught") // whatever went wrong: the widgets are still drawn with what is there
    private suspend fun fetched(): Boolean =
        try {
            (repository.refresh() != WidgetRefresh.Failed).also { ok ->
                if (!ok) FloveLog.w("widgets", "refresh failed, trying again")
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            FloveLog.w("widgets", "refresh failed: ${error.javaClass.simpleName}")
            false
        }

    /** A drawing error is logged and no more (review M18 L4): the next push or run draws again. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun draw() {
        try {
            drawing.update()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            FloveLog.w("widgets", "not drawn: ${error.javaClass.simpleName}")
        }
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

        fun stop(context: Context) {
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
