package com.hypergrapher.flove.core.location

import android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.app.ActivityManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.text.format.DateFormat
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveLog
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.LocationRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.location.BackgroundRules
import com.hypergrapher.flove.core.model.location.BackgroundTask
import com.hypergrapher.flove.core.model.location.GeoMath
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.model.location.Together
import com.hypergrapher.flove.core.notifications.NotificationChannels
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.util.Date
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import com.hypergrapher.flove.core.notifications.R as NotificationsR

/** Sharing that goes on with the phone in a pocket (docs/design/06-location.md §3): a trip, or "always". */
interface TripControl {
    /** The background service of this phone is at work, for a trip or for "always". */
    val running: StateFlow<Boolean>

    /** "On my way": starts at the server, then on the phone. Only while Flove is in front and may read the position. */
    suspend fun start(): Outcome<Unit>

    /** Ends the trip; how I shared before goes on. */
    suspend fun stop(): Outcome<Unit>

    /** Starts the service if it is not there; it finds out by itself what there is to do. */
    fun resume()

    /** I chose something that needs no background: the service and its notification go at once. */
    fun end()
}

/** What the background does, and until when a trip lasts. */
data class SharingStep(
    val task: BackgroundTask?,
    val until: Instant? = null,
)

/** The work of the service, which only keeps the process alive around it. */
@Singleton
class SharingRun
    @Inject
    constructor(
        private val device: DeviceLocation,
        private val location: LocationRepository,
        private val clock: Clock,
    ) {
        /** Follows what we both decided, from trip to "always" and back, until there is nothing left to do. */
        suspend fun follow(onStep: (SharingStep) -> Unit) {
            // after a restart by the system, session and couple are still being read; a choice that needs no
            // background is an answer too, and must not keep the notification up until the time is over
            withTimeoutOrNull(START_WITHIN_MS) {
                location.state.first { step(it, clock.now()).task != null || BackgroundRules.over(it, clock.now()) }
            } ?: return
            coroutineScope {
                val done = CompletableDeferred<Unit>()
                val work =
                    launch {
                        steps().collectLatest { step ->
                            if (step.task == null) done.complete(Unit) else onStep(step)
                            when (step.task) {
                                BackgroundTask.Trip -> report(FixRequest(EVERY_MS / 2, exact = true, background = true))
                                BackgroundTask.Always -> report(FixRequest(EVERY_MS, exact = false, background = true))
                                BackgroundTask.Wait, null -> awaitCancellation()
                            }
                        }
                    }
                done.await()
                work.cancel()
            }
        }

        private fun step(
            state: LocationState?,
            now: Instant,
        ): SharingStep {
            val may = device.permission.value
            val task =
                BackgroundRules.task(state, now, may.always).takeIf { may.access != LocationAccess.None }
            return SharingStep(task, state?.me?.tripUntil.takeIf { task == BackgroundTask.Trip })
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        private fun steps(): Flow<SharingStep> =
            combine(location.state, device.permission) { state, _ -> state }
                .transformLatest { state ->
                    val now = step(state, clock.now())
                    emit(now)
                    val until = now.until ?: return@transformLatest
                    delay((until.toEpochMilli() - clock.now().toEpochMilli()).coerceAtLeast(0))
                    // time is up, also without a connection
                    emit(step(state, until))
                    location.stopTrip()
                }.distinctUntilChanged()

        private suspend fun report(request: FixRequest) {
            val pace = Pace(EVERY_MS, AT_LEAST_M) { clock.now().toEpochMilli() }
            device.fixes(request).collect { fix ->
                // arriving does not wait for the next minute; the server decides whether we are together
                if (!pace.due(fix.point) && !(request.exact && besidePartner(fix))) return@collect
                val sent = location.report(fix.point, fix.accuracyM, device.battery())
                // offline is no reason to stop: the next reading may get through
                if (request.exact && (sent as? Outcome.Success)?.value == true) location.refresh()
            }
        }

        private suspend fun besidePartner(fix: DeviceFix): Boolean {
            val partner = location.current()?.partner?.position ?: return false
            return Together.holds(
                GeoMath.metres(fix.point, partner.point),
                fix.accuracyM,
                partner.accuracyM ?: 0f,
            )
        }

        private companion object {
            const val EVERY_MS = 60_000L
            const val AT_LEAST_M = 150f
            const val START_WITHIN_MS = 10_000L
        }
    }

@Singleton
class ServiceTripControl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val location: LocationRepository,
    ) : TripControl {
        internal val active = MutableStateFlow(false)
        internal val ends = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        override val running: StateFlow<Boolean> = active

        override suspend fun start(): Outcome<Unit> =
            when (val started = location.startTrip()) {
                is Outcome.Success -> {
                    resume()
                    Outcome.Success(Unit)
                }

                is Outcome.Failure -> {
                    started
                }
            }

        override suspend fun stop(): Outcome<Unit> =
            location.stopTrip().also {
                // the service follows the server; without a connection at least this phone goes quiet at once
                if (it is Outcome.Failure) context.stopService(Intent(context, SharingService::class.java))
            }

        override fun resume() {
            if (!active.value) SharingService.start(context)
        }

        override fun end() {
            ends.tryEmit(Unit)
        }
    }

/** Keeps the process going with a lasting notification that says what is shared and has the button to end it. */
@AndroidEntryPoint
class SharingService : Service() {
    @Inject lateinit var run: SharingRun

    @Inject lateinit var control: ServiceTripControl

    @Inject lateinit var location: LocationRepository

    @Inject lateinit var profiles: ProfileRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val following = AtomicBoolean(false)
    private val step = MutableStateFlow(SharingStep(null))

    /** The newest start this service has seen. One that is still on its way keeps it alive, see [done]. */
    @Volatile private var lastStart = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        lastStart = startId
        when (intent?.action) {
            STOP_TRIP -> answer { control.stop() }
            PAUSE -> answer { location.pause(true) }
            else -> follow()
        }
        // The system may end it when memory is short and starts it again; SharingWatch looks after it as well.
        return if (following.get()) START_STICKY else START_NOT_STICKY
    }

    private fun follow() {
        // every start has to show the notification at once, whatever turns out to be the work
        if (!show(step.value, null)) {
            done()
            return
        }
        if (!following.compareAndSet(false, true)) return
        control.active.value = true
        scope.launch {
            val showing =
                launch {
                    val name = profiles.observePartner().mapNotNull { it?.displayName }.first()
                    step.collectLatest { show(it, name) }
                }
            val work = launch { run.follow { step.value = it } }
            val end =
                launch {
                    control.ends.first()
                    work.cancel()
                }
            work.join()
            end.cancel()
            // the notification goes first, and nothing may bring it back while the service ends
            showing.cancelAndJoin()
            ServiceCompat.stopForeground(this@SharingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            following.set(false)
            done()
        }
    }

    /**
     * Ends the service unless somebody has just asked for it again: Android crashes the app when a service it was
     * asked to start is gone before it could show its notification.
     */
    private fun done() {
        stopSelf(lastStart)
    }

    /** A button of the notification. When the server cannot be told, this phone at least stops reading. */
    private fun answer(call: suspend () -> Outcome<Unit>) {
        scope.launch { if (call() is Outcome.Failure || !following.get()) done() }
    }

    override fun onDestroy() {
        control.active.value = false
        scope.cancel()
        super.onDestroy()
    }

    private data class Words(
        val title: String,
        val body: String,
        val button: String,
        val action: String,
    )

    private fun words(
        context: Context,
        step: SharingStep,
        partner: String?,
    ): Words {
        val name = partner ?: context.getString(R.string.sharing_notification_partner)
        val until = step.until
        val pause = context.getString(R.string.sharing_notification_pause)
        return when {
            until != null -> {
                Words(
                    context.getString(R.string.trip_notification_title, name),
                    context.getString(
                        R.string.trip_notification_body,
                        DateFormat.getTimeFormat(context).format(Date.from(until)),
                    ),
                    context.getString(R.string.trip_notification_stop),
                    STOP_TRIP,
                )
            }

            step.task == BackgroundTask.Wait -> {
                Words(
                    context.getString(R.string.sharing_notification_wait_title, name),
                    context.getString(R.string.sharing_notification_wait_body),
                    pause,
                    PAUSE,
                )
            }

            else -> {
                Words(
                    context.getString(R.string.sharing_notification_title, name),
                    context.getString(R.string.sharing_notification_body),
                    pause,
                    PAUSE,
                )
            }
        }
    }

    /** False when the system does not allow it (in the background, or the permission was taken away). */
    private fun show(
        step: SharingStep,
        partner: String?,
    ): Boolean {
        val context = ContextCompat.getContextForLanguage(this)
        val words = words(context, step, partner)
        val open =
            Intent(Intent.ACTION_VIEW, "flove://open/map".toUri())
                .setPackage(packageName)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        val button = Intent(this, SharingService::class.java).setAction(words.action)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val notification =
            NotificationCompat
                .Builder(context, NotificationChannels.TRIP)
                .setSmallIcon(NotificationsR.drawable.ic_notification_heart)
                .setColor(ActivityType.Location.color.toArgb())
                .setContentTitle(words.title)
                .setContentText(words.body)
                .setContentIntent(PendingIntent.getActivity(this, 0, open, flags))
                .addAction(0, words.button, PendingIntent.getService(this, 1, button, flags))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build()
        return try {
            ServiceCompat.startForeground(this, ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            true
        } catch (e: SecurityException) {
            FloveLog.w("sharing", "refused: ${e.javaClass.simpleName}")
            false
        } catch (e: IllegalStateException) {
            FloveLog.w("sharing", "refused: ${e.javaClass.simpleName}")
            false
        }
    }

    companion object {
        private const val STOP_TRIP = "com.hypergrapher.flove.STOP_TRIP"
        private const val PAUSE = "com.hypergrapher.flove.PAUSE_SHARING"
        private const val ID = 20

        /** Android 12 and later refuse this from most of the background; then SharingWatch or the open app helps. */
        internal fun start(context: Context) {
            if (!allowed(context)) return
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, SharingService::class.java))
            }.onFailure { FloveLog.w("sharing", "not started: ${it.javaClass.simpleName}") }
        }

        /**
         * Since Android 14 a location service that may not read the position is refused only after it was started, and
         * that ends the app. So it is not started at all: without a permission, or from the background without
         * "all the time".
         */
        internal fun allowed(
            context: Context,
            visible: Boolean = isVisible(),
        ): Boolean {
            fun granted(name: String) =
                ContextCompat.checkSelfPermission(context, name) == PackageManager.PERMISSION_GRANTED
            if (!granted(ACCESS_FINE_LOCATION) && !granted(ACCESS_COARSE_LOCATION)) return false
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
            return visible || granted(ACCESS_BACKGROUND_LOCATION)
        }

        private fun isVisible(): Boolean {
            val process = ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState)
            return process.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
        }
    }
}
