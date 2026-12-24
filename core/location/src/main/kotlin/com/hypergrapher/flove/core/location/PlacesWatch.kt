package com.hypergrapher.flove.core.location

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.edit
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.FloveLog
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.LocationListener
import com.hypergrapher.flove.core.data.LocationRepository
import com.hypergrapher.flove.core.data.SessionRepository
import com.hypergrapher.flove.core.data.SignOutHook
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.location.GeofenceRules
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.model.location.WatchedCircle
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlin.coroutines.resume

/** The system's list of circles; an interface, so the rules around it are tested without Play services. */
interface Geofences {
    /** What was registered: place id to its signature. Empty after [forget]. */
    fun registered(): Map<String, String>

    suspend fun add(places: List<WatchedCircle>): Boolean

    suspend fun remove(ids: List<String>)

    /** The system has dropped them all (a restart, or location was switched off). What I was [inside] stays known. */
    fun forget()

    /** The circles I arrived in and have not left. */
    fun inside(): Set<String>

    fun setInside(
        id: String,
        inside: Boolean,
    )
}

/**
 * Keeps the phone's circles the same as our places (docs/design/06-location.md §4): after every answer of the server,
 * when the permission changes and after a restart. When we stop sharing, all of them go.
 */
@Singleton
class PlacesWatch
    @Inject
    constructor(
        private val geofences: Geofences,
        private val device: DeviceLocation,
        private val events: PlaceEvents,
        private val clock: Clock,
    ) : LocationListener,
        SignOutHook {
        private val lock = Mutex()

        override suspend fun onState(state: LocationState?) {
            sync(state)
        }

        /** True when the system watches everything it should. */
        private suspend fun sync(state: LocationState?): Boolean =
            lock.withLock {
                device.recheck()
                val wanted = if (device.permission.value.placesWork) GeofenceRules.wanted(state) else emptyList()
                val diff = GeofenceRules.diff(geofences.registered(), wanted)
                if (diff.remove.isNotEmpty()) geofences.remove(diff.remove)
                diff.add.isEmpty() || geofences.add(diff.add)
            }

        /**
         * After the system lost the circles. Nobody noticed a departure meanwhile, so where I am now decides: clearly
         * outside of a circle I was in is a departure (review M20 M2). False: not everything is watched yet.
         */
        internal suspend fun setUpAgain(state: LocationState?): Boolean {
            val watched = sync(state)
            val left = GeofenceRules.wanted(state).filter { it.id in geofences.inside() }
            val fix = (if (left.isEmpty()) null else device.current()) ?: return watched
            left.filter { GeofenceRules.outside(it, fix.point, fix.accuracyM) }.forEach {
                geofences.setInside(it.id, false)
                events.report(it.id, arrived = false, clock.now().toEpochMilli())
            }
            return watched
        }

        override suspend fun onGone() = onUserGone()

        override suspend fun onUserGone() = lock.withLock { geofences.remove(geofences.registered().keys.toList()) }
    }

@Singleton
@SuppressLint("MissingPermission") // PlacesWatch checks it; a permission taken away meanwhile is caught
class PlayGeofences
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : Geofences {
        private val client by lazy { LocationServices.getGeofencingClient(context) }
        private val prefs by lazy { context.getSharedPreferences("geofences", Context.MODE_PRIVATE) }
        private val insidePrefs by lazy { context.getSharedPreferences("geofences-inside", Context.MODE_PRIVATE) }

        private val pending: PendingIntent
            get() {
                // the system writes the event into the intent, so it has to be mutable
                val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val intent = Intent(context, GeofenceReceiver::class.java)
                return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or mutable)
            }

        override fun registered(): Map<String, String> =
            prefs.all.mapNotNull { (id, signature) -> (signature as? String)?.let { id to it } }.toMap()

        override suspend fun add(places: List<WatchedCircle>): Boolean {
            val request =
                GeofencingRequest
                    .Builder()
                    // Nothing on registration: a place made at home must not say "arrived at home".
                    .setInitialTrigger(0)
                    .addGeofences(places.map(::circle))
                    .build()
            val added = done { client.addGeofences(request, pending) }
            if (added) prefs.edit { places.forEach { putString(it.id, GeofenceRules.signature(it)) } }
            return added
        }

        override suspend fun remove(ids: List<String>) {
            if (ids.isEmpty()) return
            done { client.removeGeofences(ids) }
            prefs.edit { ids.forEach(::remove) }
            insidePrefs.edit { ids.forEach(::remove) }
        }

        override fun forget() = prefs.edit { clear() }

        override fun inside(): Set<String> = insidePrefs.all.keys.toSet()

        override fun setInside(
            id: String,
            inside: Boolean,
        ) = insidePrefs.edit { if (inside) putBoolean(id, true) else remove(id) }

        private fun circle(place: WatchedCircle): Geofence =
            Geofence
                .Builder()
                .setRequestId(place.id)
                .setCircularRegion(place.lat, place.lng, place.radiusM.toFloat())
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                // arriving counts after two minutes inside, so driving past stays quiet
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_DWELL or Geofence.GEOFENCE_TRANSITION_EXIT)
                .setLoiteringDelay(LOITERING_MS)
                .setNotificationResponsiveness(RESPONSE_MS)
                .build()

        private suspend fun done(call: () -> com.google.android.gms.tasks.Task<Void>): Boolean =
            suspendCancellableCoroutine { next ->
                try {
                    call().addOnCompleteListener { task ->
                        task.exception?.let { FloveLog.w("places", "geofences: ${it.javaClass.simpleName}") }
                        if (next.isActive) next.resume(task.isSuccessful)
                    }
                } catch (e: SecurityException) {
                    FloveLog.w("places", "geofences: ${e.javaClass.simpleName}")
                    next.resume(false)
                }
            }

        private companion object {
            const val LOITERING_MS = 2 * 60 * 1000
            const val RESPONSE_MS = 60 * 1000
        }
    }

/** Tells the server about arrivals and departures, in order. */
fun interface PlaceEvents {
    fun report(
        placeId: String,
        arrived: Boolean,
        at: Long,
    )
}

class WorkPlaceEvents
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : PlaceEvents {
        override fun report(
            placeId: String,
            arrived: Boolean,
            at: Long,
        ) = PlaceEventWorker.enqueue(context, placeId, arrived, at)
    }

/** The system saw me arrive or leave; the network part is a job, because a receiver has only seconds. */
@AndroidEntryPoint
class GeofenceReceiver : BroadcastReceiver() {
    @Inject lateinit var geofences: Geofences

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) {
            FloveLog.w("places", "event error ${event.errorCode}")
            // location was switched off, and with it every circle is gone: they are set up again (review M20 M3)
            if (event.errorCode == GeofenceStatusCodes.GEOFENCE_NOT_AVAILABLE) PlacesRestartWorker.enqueue(context)
            return
        }
        val arrived =
            when (event.geofenceTransition) {
                Geofence.GEOFENCE_TRANSITION_DWELL -> true
                Geofence.GEOFENCE_TRANSITION_EXIT -> false
                else -> return
            }
        val at = event.triggeringLocation?.time ?: System.currentTimeMillis()
        event.triggeringGeofences.orEmpty().forEach {
            geofences.setInside(it.requestId, arrived)
            PlaceEventWorker.enqueue(context, it.requestId, arrived, at)
        }
    }
}

/** A restart or an update ends the service and the system forgets every circle: both are set up again. */
class PlacesRestartReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        // right here: these two broadcasts are among the few moments a service may start in the background
        if (SharingWatch.isNeeded(context)) SharingService.start(context)
        PlacesRestartWorker.enqueue(context)
    }
}

/** Tells the server about one arrival or departure. */
class PlaceEventWorker(
    context: Context,
    params: WorkerParameters,
    private val location: LocationRepository,
    private val session: SessionRepository,
) : CoroutineWorker(context, params) {
    @Suppress("ReturnCount") // each early return is one reason to be done
    override suspend fun doWork(): Result {
        val place = inputData.getString(PLACE) ?: return Result.success()
        // the job may be what started the process: the session is still being read
        when (session.awaitSession()) {
            is SessionState.SignedIn -> Unit
            SessionState.SignedOut -> return Result.success()
            SessionState.Unknown -> return Result.retry()
        }
        val at = Instant.ofEpochMilli(inputData.getLong(AT, 0))
        val result = location.reportPlaceEvent(place, inputData.getBoolean(ARRIVED, true), at)
        val error = (result as? Outcome.Failure)?.error ?: return Result.success()
        // only the network is worth another try; a place that is gone or a sharing that stopped is not
        return if (error == FloveError.Network && runAttemptCount < TRIES) Result.retry() else Result.success()
    }

    companion object {
        private const val PLACE = "place"
        private const val ARRIVED = "arrived"
        private const val AT = "at"
        private const val TRIES = 6
        private const val BACKOFF_SECONDS = 30L

        fun enqueue(
            context: Context,
            placeId: String,
            arrived: Boolean,
            at: Long,
        ) {
            val request =
                OneTimeWorkRequestBuilder<PlaceEventWorker>()
                    .setInputData(workDataOf(PLACE to placeId, ARRIVED to arrived, AT to at))
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                    .build()
            // in order: "left" never overtakes "arrived"
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork("place-events", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}

/** Sets the circles up again from what the phone knew last; no network needed. */
class PlacesRestartWorker(
    context: Context,
    params: WorkerParameters,
    private val location: LocationRepository,
    private val session: SessionRepository,
    private val geofences: Geofences,
    private val watch: PlacesWatch,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // another try only adds what is still missing
        if (runAttemptCount == 0) geofences.forget()
        return when (session.awaitSession()) {
            // while location is off the system takes no circle; it is tried again, later and later
            is SessionState.SignedIn -> if (watch.setUpAgain(location.current())) Result.success() else Result.retry()

            SessionState.SignedOut -> Result.success()

            SessionState.Unknown -> Result.retry()
        }
    }

    companion object {
        fun enqueue(context: Context) {
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork(
                    "places-restart",
                    ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<PlacesRestartWorker>()
                        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                        .build(),
                )
        }
    }
}

/** Creates the jobs of this module; the app's worker configuration delegates to it (see FloveApplication). */
class LocationWorkerFactory
    @Inject
    constructor(
        private val location: Provider<LocationRepository>,
        private val session: Provider<SessionRepository>,
        private val geofences: Provider<Geofences>,
        private val watch: Provider<PlacesWatch>,
        private val device: Provider<DeviceLocation>,
        private val control: Provider<TripControl>,
        private val clock: Clock,
    ) : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters,
        ) = when (workerClassName) {
            PlaceEventWorker::class.java.name -> {
                PlaceEventWorker(appContext, workerParameters, location.get(), session.get())
            }

            PlacesRestartWorker::class.java.name -> {
                PlacesRestartWorker(
                    appContext,
                    workerParameters,
                    location.get(),
                    session.get(),
                    geofences.get(),
                    watch.get(),
                )
            }

            WishWorker::class.java.name -> {
                WishWorker(appContext, workerParameters, location.get(), session.get())
            }

            SharingWatchWorker::class.java.name -> {
                SharingWatchWorker(
                    appContext,
                    workerParameters,
                    location.get(),
                    session.get(),
                    device.get(),
                    control.get(),
                    clock,
                )
            }

            else -> {
                null
            }
        }
    }
