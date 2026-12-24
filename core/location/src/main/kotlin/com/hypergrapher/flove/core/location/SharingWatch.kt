package com.hypergrapher.flove.core.location

import android.content.Context
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.LocationListener
import com.hypergrapher.flove.core.data.LocationRepository
import com.hypergrapher.flove.core.data.SessionRepository
import com.hypergrapher.flove.core.data.SignOutHook
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.location.BackgroundRules
import com.hypergrapher.flove.core.model.location.BackgroundTask
import com.hypergrapher.flove.core.model.location.LocationState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Looks after the background service (docs/design/06-location.md §3): phones end services, above all to save battery.
 * While one is needed a job checks every 15 minutes, and a restart of the phone starts it again.
 */
@Singleton
class SharingWatch
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val device: DeviceLocation,
        private val clock: Clock,
        private val control: Provider<TripControl>,
    ) : LocationListener,
        SignOutHook {
        override suspend fun onState(state: LocationState?) {
            device.recheck()
            keep(BackgroundRules.task(state, clock.now(), device.permission.value.always) != null)
            if (BackgroundRules.over(state, clock.now())) control.get().end()
        }

        override suspend fun onGone() = onUserGone()

        override suspend fun onUserGone() {
            keep(false)
            control.get().end()
        }

        private fun keep(needed: Boolean) {
            if (isNeeded(context) == needed) return
            prefs(context).edit { putBoolean(NEEDED, needed) }
            val jobs = WorkManager.getInstance(context)
            if (needed) {
                val look =
                    PeriodicWorkRequestBuilder<SharingWatchWorker>(EVERY_MINUTES, TimeUnit.MINUTES)
                        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                        .build()
                jobs.enqueueUniquePeriodicWork(JOB, ExistingPeriodicWorkPolicy.UPDATE, look)
            } else {
                jobs.cancelUniqueWork(JOB)
            }
        }

        companion object {
            private const val JOB = "sharing-watch"
            private const val NEEDED = "needed"
            private const val EVERY_MINUTES = 15L

            private fun prefs(context: Context) = context.getSharedPreferences("sharing", Context.MODE_PRIVATE)

            /** What the last answer of the server meant for this phone; read at once after a restart. */
            internal fun isNeeded(context: Context) = prefs(context).getBoolean(NEEDED, false)
        }
    }

/** Starts the service again, or, where Android refuses that, at least tells where I am now. */
class SharingWatchWorker(
    context: Context,
    params: WorkerParameters,
    private val location: LocationRepository,
    private val session: SessionRepository,
    private val device: DeviceLocation,
    private val control: TripControl,
    private val clock: Clock,
) : CoroutineWorker(context, params) {
    @Suppress("ReturnCount") // each early return is one reason to be done
    override suspend fun doWork(): Result {
        when (session.awaitSession()) {
            is SessionState.SignedIn -> Unit
            SessionState.SignedOut -> return Result.success()
            SessionState.Unknown -> return Result.retry()
        }
        if (control.running.value) {
            // it waits for my partner to go on, and the push that says so may be lost (review M20 L11)
            if (task() == BackgroundTask.Wait) location.refresh()
            return Result.success()
        }
        location.refresh()
        val task = task()
        if (task == null || task == BackgroundTask.Wait) return Result.success()
        control.resume()
        if (withTimeoutOrNull(START_MS) { control.running.first { it } } == true) return Result.success()
        device.current()?.let { location.report(it.point, it.accuracyM, device.battery()) }
        return Result.success()
    }

    private suspend fun task() = BackgroundRules.task(location.current(), clock.now(), device.permission.value.always)

    private companion object {
        const val START_MS = 3_000L
    }
}
