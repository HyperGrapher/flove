package com.hypergrapher.flove.core.location

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hypergrapher.flove.core.data.LocationRepository
import com.hypergrapher.flove.core.data.LocationSendLater
import com.hypergrapher.flove.core.data.SessionRepository
import com.hypergrapher.flove.core.model.SessionState
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Tells the server about a pause or a stop it could not hear, until it did (review M20 H1). */
class WishWorker(
    context: Context,
    params: WorkerParameters,
    private val location: LocationRepository,
    private val session: SessionRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        when (session.awaitSession()) {
            is SessionState.SignedIn -> if (location.sendWaiting()) Result.success() else Result.retry()
            SessionState.SignedOut -> Result.success()
            SessionState.Unknown -> Result.retry()
        }
}

class WorkLocationSendLater
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : LocationSendLater {
        override fun whenOnline() {
            val request =
                OneTimeWorkRequestBuilder<WishWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                    .build()
            // only a new wish asks for this; it starts with a short wait again
            WorkManager.getInstance(context).enqueueUniqueWork("location-wish", ExistingWorkPolicy.REPLACE, request)
        }

        private companion object {
            const val BACKOFF_SECONDS = 15L
        }
    }
