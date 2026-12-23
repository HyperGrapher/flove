package com.hypergrapher.flove.core.notifications

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.hypergrapher.flove.core.common.FloveLog
import com.hypergrapher.flove.core.data.WidgetPlacementListener
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider

/** Asks for the token to be registered again once the network is back (review M07 M2). */
fun interface PushTokenRetry {
    fun schedule()
}

class WorkManagerPushTokenRetry
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : PushTokenRetry {
        override fun schedule() {
            val request =
                OneTimeWorkRequestBuilder<PushTokenWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                    .build()
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }

        private companion object {
            const val WORK_NAME = "push-token-register"
            const val BACKOFF_SECONDS = 30L
        }
    }

/**
 * A widget was placed or the last one removed: the token is registered again, which carries the flag (review M18 M1).
 * As a job of its own, because the change usually happens in a process without the app, possibly offline. Appended,
 * so a change during a running registration is not lost.
 */
class PushTokenWidgetsChanged
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : WidgetPlacementListener {
        override fun onPlacementChanged() {
            val request =
                OneTimeWorkRequestBuilder<PushTokenWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        internal companion object {
            const val WORK_NAME = "push-token-widgets"
        }
    }

/** Registers the current token; retries (with WorkManager's backoff) while the registration fails. */
class PushTokenWorker(
    context: Context,
    params: WorkerParameters,
    private val registrar: PushTokenRegistrar,
) : CoroutineWorker(context, params) {
    @Suppress("TooGenericExceptionCaught") // any failure means: try again later
    override suspend fun doWork(): Result =
        try {
            if (registrar.registerCurrent()) Result.success() else Result.retry()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            FloveLog.w(TAG, "token registration failed: ${error.javaClass.simpleName}")
            Result.retry()
        }

    private companion object {
        const val TAG = "PushTokenWorker"
    }
}

/** Creates [PushTokenWorker]; the app's worker configuration delegates to it (see FloveApplication). */
class PushWorkerFactory
    @Inject
    constructor(
        private val registrar: Provider<PushTokenRegistrar>,
    ) : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters,
        ) = if (workerClassName == PushTokenWorker::class.java.name) {
            PushTokenWorker(appContext, workerParameters, registrar.get())
        } else {
            null
        }
    }
