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

/** The background service without Android: it runs from [start] or [resume] on. */
class FakeTripControl(
    private val location: LocationRepository,
) : TripControl {
    override val running = MutableStateFlow(false)
    var resumed = 0

    override suspend fun start(): Outcome<Unit> = location.startTrip().map { running.value = true }

    override suspend fun stop(): Outcome<Unit> = location.stopTrip().also { running.value = false }

    override fun resume() {
        resumed++
        running.value = true
    }

    override fun end() {
        running.value = false
    }
}
