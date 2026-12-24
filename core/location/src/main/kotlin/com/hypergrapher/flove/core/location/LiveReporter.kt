package com.hypergrapher.flove.core.location

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.ApplicationScope
import com.hypergrapher.flove.core.data.ForegroundState
import com.hypergrapher.flove.core.data.LocationRepository
import com.hypergrapher.flove.core.model.location.BackgroundRules
import com.hypergrapher.flove.core.model.location.LiveRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * While Flove is open (docs/design/06-location.md §3): tells where I am as long as both of us share and the background
 * service does not already do it, and starts that service when a trip or "always" needs it.
 */
@Singleton
class LiveReporter
    @Inject
    constructor(
        private val device: DeviceLocation,
        private val location: LocationRepository,
        private val foreground: ForegroundState,
        private val trip: TripControl,
        private val clock: Clock,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        private val started = AtomicBoolean(false)

        /** Called by the activity; a second call does nothing. */
        fun start() {
            if (started.compareAndSet(false, true)) {
                scope.launch { run() }
                scope.launch { keepUp() }
            }
        }

        /**
         * Starts the background service whenever it is needed and not there: after choosing "always", and when Flove is
         * opened again after the system ended it. From an open app Android always allows that.
         */
        internal suspend fun keepUp() =
            coroutineScope {
                launch { foreground.isForeground.filter { it }.collect { location.refresh() } }
                combine(
                    foreground.isForeground,
                    location.state,
                    device.permission,
                    trip.running,
                ) { inFront, state, may, running ->
                    val task = BackgroundRules.task(state, clock.now(), may.always)
                    inFront && !running && task != null && may.access != LocationAccess.None
                }.distinctUntilChanged().collect { missing -> if (missing) trip.resume() }
            }

        @OptIn(ExperimentalCoroutinesApi::class)
        internal suspend fun run() {
            val wanted =
                combine(
                    foreground.isForeground,
                    location.state.map { LiveRules.reports(it, clock.now()) },
                    trip.running,
                    device.permission.map { it.access },
                ) { inFront, sharing, inService, access ->
                    access.takeIf { inFront && sharing && !inService && it != LocationAccess.None }
                }.distinctUntilChanged()
            wanted
                .flatMapLatest { access ->
                    if (access == null) {
                        emptyFlow()
                    } else {
                        device.fixes(FixRequest(LiveRules.EVERY_MS / 2, exact = false))
                    }
                }.collect { report(it) }
        }

        private val pace = Pace(LiveRules.EVERY_MS, LiveRules.AT_LEAST_M) { clock.now().toEpochMilli() }

        private suspend fun report(fix: DeviceFix) {
            if (pace.due(fix.point)) location.report(fix.point, fix.accuracyM, device.battery())
        }
    }
