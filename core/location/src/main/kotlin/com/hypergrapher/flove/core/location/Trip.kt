package com.hypergrapher.flove.core.location

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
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
import com.hypergrapher.flove.core.model.location.TripRules
import com.hypergrapher.flove.core.notifications.NotificationChannels
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.Date
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import com.hypergrapher.flove.core.notifications.R as NotificationsR

/** "On my way" (docs/design/06-location.md §3): one trip, told while it lasts, also with the phone in a pocket. */
interface TripControl {
    /** This phone is telling about a trip right now. */
    val running: StateFlow<Boolean>

    /** Starts at the server, then on the phone. Only while Flove is in front and may read the position. */
    suspend fun start(): Outcome<Unit>

    suspend fun stop(): Outcome<Unit>

    /** Goes on with a trip that lost its service (the app was closed by the system) while it still runs. */
    fun resume(until: Instant)
}

/** What the trip does until it ends; the service only keeps the process alive around it. */
@Singleton
class TripRun
    @Inject
    constructor(
        private val device: DeviceLocation,
        private val location: LocationRepository,
        private val clock: Clock,
    ) {
        /** Returns why the trip ended; the server has been told. */
        suspend fun follow(until: Instant): TripRules.End {
            val end = MutableStateFlow<TripRules.End?>(null)
            coroutineScope {
                val timer =
                    launch {
                        delay((until.toEpochMilli() - clock.now().toEpochMilli()).coerceAtLeast(0))
                        end.value = TripRules.End.TimeUp
                    }
                val reports =
                    launch {
                        val pace = Pace(EVERY_MS, AT_LEAST_M) { clock.now().toEpochMilli() }
                        device.fixes(FixRequest(EVERY_MS / 2, exact = true)).collect { fix ->
                            var sharing = true
                            if (pace.due(fix.point)) {
                                val sent = location.report(fix.point, fix.accuracyM, device.battery(), until)
                                // offline is no reason to stop: the next minute may work
                                sharing = (sent as? Outcome.Success)?.value ?: true
                                if (sharing) location.refresh()
                            }
                            val now = location.current()
                            val partner = now?.partner?.position?.point
                            val stopped = now != null && !now.me.onTrip(clock.now())
                            TripRules
                                .end(clock.now(), until, fix.point, partner, sharing && !stopped)
                                ?.let { end.value = it }
                        }
                    }
                end.first { it != null }
                timer.cancel()
                reports.cancel()
            }
            location.stopTrip()
            return checkNotNull(end.value)
        }

        private companion object {
            const val EVERY_MS = 60_000L
            const val AT_LEAST_M = 150f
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
        override val running: StateFlow<Boolean> = active

        override suspend fun start(): Outcome<Unit> =
            when (val started = location.startTrip()) {
                is Outcome.Success -> {
                    resume(started.value)
                    Outcome.Success(Unit)
                }

                is Outcome.Failure -> {
                    started
                }
            }

        /** Not cancellable: ending the service also ends whoever asked from inside it. */
        override suspend fun stop(): Outcome<Unit> =
            withContext(NonCancellable) {
                context.stopService(Intent(context, TripService::class.java))
                location.stopTrip()
            }

        override fun resume(until: Instant) {
            if (active.value) return
            val intent = Intent(context, TripService::class.java).putExtra(TripService.UNTIL, until.toEpochMilli())
            // Android 12 and later refuse this from the background; the trip then goes on when the app is opened.
            runCatching { ContextCompat.startForegroundService(context, intent) }
                .onFailure { FloveLog.w("trip", "not started: ${it.javaClass.simpleName}") }
        }
    }

/** Keeps the trip going with a lasting notification that has a Stop button. */
@AndroidEntryPoint
class TripService : Service() {
    @Inject lateinit var run: TripRun

    @Inject lateinit var control: ServiceTripControl

    @Inject lateinit var profiles: ProfileRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val following = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent?.action == STOP) {
            // the notification's button: gone at once, the server hears it right after
            scope.launch {
                control.stop()
                stopSelf()
            }
            return START_NOT_STICKY
        }
        val until = Instant.ofEpochMilli(intent?.getLongExtra(UNTIL, 0) ?: 0)
        if (!showNotification(until, null)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (following.compareAndSet(false, true)) {
            control.active.value = true
            scope.launch {
                val name = profiles.observePartner().mapNotNull { it?.displayName }.first()
                showNotification(until, name)
            }
            scope.launch {
                run.follow(until)
                stopSelf()
            }
        }
        // not sticky: a service that the system starts again in the background may not read the position anyway
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        control.active.value = false
        scope.cancel()
        super.onDestroy()
    }

    /** False when the system does not allow it (the permission was taken away). */
    private fun showNotification(
        until: Instant,
        partner: String?,
    ): Boolean {
        val context = ContextCompat.getContextForLanguage(this)
        val name = partner ?: context.getString(R.string.trip_notification_partner)
        val time = DateFormat.getTimeFormat(context).format(Date.from(until))
        val open =
            Intent(Intent.ACTION_VIEW, "flove://open/map".toUri())
                .setPackage(packageName)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        val stop = Intent(this, TripService::class.java).setAction(STOP)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val notification =
            NotificationCompat
                .Builder(context, NotificationChannels.TRIP)
                .setSmallIcon(NotificationsR.drawable.ic_notification_heart)
                .setColor(ActivityType.Location.color.toArgb())
                .setContentTitle(context.getString(R.string.trip_notification_title, name))
                .setContentText(context.getString(R.string.trip_notification_body, time))
                .setContentIntent(PendingIntent.getActivity(this, 0, open, flags))
                .addAction(
                    0,
                    context.getString(R.string.trip_notification_stop),
                    PendingIntent.getService(this, 1, stop, flags),
                ).setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build()
        return try {
            ServiceCompat.startForeground(this, ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            true
        } catch (e: SecurityException) {
            FloveLog.w("trip", "refused: ${e.javaClass.simpleName}")
            false
        } catch (e: IllegalStateException) {
            FloveLog.w("trip", "refused: ${e.javaClass.simpleName}")
            false
        }
    }

    companion object {
        internal const val UNTIL = "until"
        private const val STOP = "com.hypergrapher.flove.STOP_TRIP"
        private const val ID = 20
    }
}
