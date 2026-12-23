package com.hypergrapher.flove.core.location

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.ApplicationScope
import com.hypergrapher.flove.core.data.ForegroundState
import com.hypergrapher.flove.core.data.LocationRepository
import com.hypergrapher.flove.core.model.location.LiveRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
 * "While we're both on" (docs/design/06-location.md §3): tells where I am only while Flove is in front, both of us
 * share and no trip runs. In every other moment nothing listens to the phone's position.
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
                scope.launch { resumeTrips() }
            }
        }

        /** Opening Flove goes on with a trip whose service the system ended (§3). */
        internal suspend fun resumeTrips() {
            foreground.isForeground.filter { it }.collect {
                location.refresh()
                val until = location.current()?.me?.tripUntil ?: return@collect
                val may = device.permission.value.access != LocationAccess.None
                if (until.isAfter(clock.now()) && !trip.running.value && may) trip.resume(until)
            }
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        internal suspend fun run() {
            val wanted =
                combine(
                    foreground.isForeground,
                    location.state.map { LiveRules.reports(it) },
                    trip.running,
                    device.permission.map { it.access },
                ) { inFront, sharing, onTrip, access ->
                    access.takeIf { inFront && sharing && !onTrip && it != LocationAccess.None }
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
