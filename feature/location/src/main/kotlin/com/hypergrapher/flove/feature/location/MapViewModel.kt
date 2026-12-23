package com.hypergrapher.flove.feature.location

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.data.LocationRepository
import com.hypergrapher.flove.core.data.RitualsRepository
import com.hypergrapher.flove.core.location.DeviceLocation
import com.hypergrapher.flove.core.location.LocationPermission
import com.hypergrapher.flove.core.location.TripControl
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.location.GeoMath
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.model.location.Place
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

data class MapUiState(
    val loaded: Boolean = false,
    val location: LocationState = LocationState(),
    val people: GamePeople = GamePeople(),
    val permission: LocationPermission = LocationPermission(),
    val now: Instant = Instant.EPOCH,
    val busy: Boolean = false,
) {
    /** How far apart we are, once both positions are known. */
    val apartM: Double?
        get() {
            val mine = location.me.position ?: return null
            val theirs = location.partner.position ?: return null
            return GeoMath.metres(mine.point, theirs.point)
        }

    /** Where my partner arrived last and still is. */
    val partnerPlace: Place? get() =
        location.partner.atPlace?.let { at ->
            location.places.firstOrNull { it.id == at.id }
        }

    val myTripUntil: Instant? get() = location.me.tripUntil?.takeIf { it.isAfter(now) && location.active }
    val partnerOnTrip: Boolean get() = location.active && location.partner.onTrip(now)
}

/** The map of the two of us (docs/design/06-location.md §6). */
@HiltViewModel
class MapViewModel
    @Inject
    constructor(
        private val location: LocationRepository,
        private val rituals: RitualsRepository,
        private val device: DeviceLocation,
        private val trip: TripControl,
        clock: Clock,
        people: GamePeopleSource,
    ) : ViewModel() {
        private val busy = MutableStateFlow(false)
        private val notes = Channel<LocationNote>(Channel.BUFFERED)
        val note: Flow<LocationNote> = notes.receiveAsFlow()

        val state: StateFlow<MapUiState> =
            combine(
                location.state,
                people.people,
                device.permission,
                ticks(clock),
                busy,
            ) { where, both, permission, now, isBusy ->
                MapUiState(where != null, where ?: LocationState(), both, permission, now, isBusy)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MapUiState())

        /** Listens to the server for as long as the map is on screen; the caller cancels it. */
        suspend fun watch() {
            device.recheck()
            location.watch()
        }

        fun startTrip() = act { trip.start() }

        fun stopTrip() = act { trip.stop() }

        fun pause(paused: Boolean) =
            act {
                if (paused && trip.running.value) trip.stop()
                location.pause(paused)
            }

        fun nudge() = act(LocationNote.NudgeSent) { rituals.sendNudge() }

        fun onPermissionAnswer() = device.recheck()

        private fun act(
            done: LocationNote? = null,
            call: suspend () -> Outcome<*>,
        ) {
            if (busy.value) return
            busy.value = true
            viewModelScope.launch {
                val result = call()
                busy.value = false
                (LocationNote.of(result) ?: done)?.let { notes.send(it) }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
