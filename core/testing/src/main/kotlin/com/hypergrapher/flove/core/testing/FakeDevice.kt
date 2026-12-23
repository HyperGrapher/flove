package com.hypergrapher.flove.core.testing

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.common.map
import com.hypergrapher.flove.core.data.LocationRepository
import com.hypergrapher.flove.core.location.DeviceFix
import com.hypergrapher.flove.core.location.DeviceLocation
import com.hypergrapher.flove.core.location.FixRequest
import com.hypergrapher.flove.core.location.LocationAccess
import com.hypergrapher.flove.core.location.LocationPermission
import com.hypergrapher.flove.core.location.TripControl
import com.hypergrapher.flove.core.model.location.GeoPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import java.time.Instant

/** A phone whose position the test decides. */
class FakeDeviceLocation : DeviceLocation {
    override val permission = MutableStateFlow(LocationPermission(LocationAccess.Precise, always = true))

    /** Send a reading to whoever listens. */
    val readings = MutableSharedFlow<DeviceFix>(extraBufferCapacity = 8)

    /** Who reads right now; nobody must when nothing is shared. */
    val open = mutableListOf<FixRequest>()
    var here: DeviceFix? = null
    var names: Map<GeoPoint, String> = emptyMap()
    var rechecks = 0

    override fun recheck() {
        rechecks++
    }

    override fun fixes(request: FixRequest): Flow<DeviceFix> =
        readings.onStart { open += request }.onCompletion { open -= request }

    override suspend fun current() = here

    override fun battery(): Int? = 80

    override suspend fun nameOf(point: GeoPoint): String? = names[point]
}

/** A trip without a service. */
class FakeTripControl(
    private val location: LocationRepository,
) : TripControl {
    override val running = MutableStateFlow(false)
    val resumed = mutableListOf<Instant>()

    override suspend fun start(): Outcome<Unit> = location.startTrip().map { running.value = true }

    override suspend fun stop(): Outcome<Unit> {
        running.value = false
        return location.stopTrip()
    }

    override fun resume(until: Instant) {
        resumed += until
        running.value = true
    }
}
