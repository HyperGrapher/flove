package com.hypergrapher.flove.core.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.hypergrapher.flove.core.common.FloveLog
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.RealtimeSignal
import kotlinx.coroutines.CancellationException
import java.time.Duration

/**
 * A push woke the phone: refreshes what its feed type affects, through the same [SyncDispatcher] as realtime
 * (docs/design/09-notifications.md section 3). A normal one-time job rather than an expedited one: expedited work below
 * Android 12 needs a visible foreground notification, which the S7 Edge would show.
 */
class SyncWorker(
    context: Context,
    params: WorkerParameters,
    private val dispatcher: SyncDispatcher,
    private val session: SessionRepository,
    private val widgets: Set<WidgetUpdater>,
) : CoroutineWorker(context, params) {
    @Suppress("TooGenericExceptionCaught") // any failure means: try again later (WorkManager backs off)
    override suspend fun doWork(): Result {
        val type = inputData.getString(KEY_TYPE)
        return try {
            // the push may have started the process: without the session nothing below knows whose data to fetch
            when (session.awaitSession()) {
                is SessionState.SignedIn -> {
                    dispatcher.dispatch(listOf(RealtimeSignal.FeedEventInserted(type)))
                    draw()
                    Result.success()
                }

                SessionState.SignedOut -> {
                    Result.success()
                }

                // a slow cold start: dropping the push would leave the widgets old for hours
                SessionState.Unknown -> {
                    FloveLog.w("sync", "session still unknown, trying again")
                    Result.retry()
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            FloveLog.w("sync", "push sync failed: ${error.javaClass.simpleName}")
            Result.retry()
        }
    }

    /** A launcher or Glance error must not make the fetched data be fetched again (review M18 L4). */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun draw() {
        widgets.forEach {
            try {
                it.update()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                FloveLog.w("sync", "widgets not drawn: ${error.javaClass.simpleName}")
            }
        }
    }

    companion object {
        const val KEY_TYPE = "type"

        fun enqueue(
            context: Context,
            type: String?,
        ) {
            // One pending refresh per type: a burst of pushes of the same type refreshes once, and the refresh waits
            // for a network (review M07 L4).
            val request =
                OneTimeWorkRequestBuilder<SyncWorker>()
                    .setInputData(workDataOf(KEY_TYPE to type))
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork("sync-push-${type.orEmpty()}", ExistingWorkPolicy.REPLACE, request)
        }

        /**
         * Tries again in half a minute, and only online: for answers that could not be sent (M14). Appended, so a run
         * that fails again never cancels itself.
         */
        fun enqueueRetry(
            context: Context,
            type: String,
        ) {
            val request =
                OneTimeWorkRequestBuilder<SyncWorker>()
                    .setInputData(workDataOf(KEY_TYPE to type))
                    .setInitialDelay(RETRY_DELAY)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork("sync-retry-$type", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        private val RETRY_DELAY = Duration.ofSeconds(30)
    }
}
