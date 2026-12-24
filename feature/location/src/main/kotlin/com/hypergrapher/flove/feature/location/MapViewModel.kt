package com.hypergrapher.flove.feature.location

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.data.LocationRepository
import com.hypergrapher.flove.core.data.RitualsRepository
import com.hypergrapher.flove.core.location.DeviceFix
import com.hypergrapher.flove.core.location.DeviceLocation
import com.hypergrapher.flove.core.location.FixRequest
import com.hypergrapher.flove.core.location.LocationPermission
import com.hypergrapher.flove.core.location.TripControl
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.location.GeoMath
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.model.location.LocationWish
import com.hypergrapher.flove.core.model.location.Place
import com.hypergrapher.flove.core.model.location.ShareMode
import com.hypergrapher.flove.core.model.location.Together
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class MapUiState(
    val loaded: Boolean = false,
    val location: LocationState = LocationState(),
    val people: GamePeople = GamePeople(),
    val permission: LocationPermission = LocationPermission(),
    val now: Instant = Instant.EPOCH,
    val busy: Boolean = false,
    /** Where this phone is, only for the distance on this screen; nobody is told because of it. */
    val here: DeviceFix? = null,
) {
    /** How far apart we are, once both positions are known. */
    val apartM: Double?
        get() {
            val mine = here?.point ?: location.me.position?.point ?: return null
            val theirs = location.partner.position ?: return null
            return GeoMath.metres(mine, theirs.point)
        }

    private fun partnerAge(): Duration =
        location.partner.position
            ?.let { Duration.between(it.updatedAt, now) } ?: ChronoUnit.FOREVER.duration

    /** Recent enough for a trip to notice that we are together. */
    val partnerKnown: Boolean get() = partnerAge() <= Together.KNOWN

    /** What I stopped and the server has not heard yet; not while the call is still on its way. */
    val waiting: LocationWish.Kind? get() = location.waiting.takeIf { !busy }

    /** Nothing to be on the way to: the button for a trip rests until we are apart again. */
    val together: Boolean
        get() {
            val apart = apartM ?: return false
            // an old spot says nothing about now: the server sets off just the same (review M20 H2)
            if (partnerAge() > Together.FRESH) return false
            val mine = here?.accuracyM ?: location.me.position?.accuracyM ?: 0f
            return Together.holds(apart, mine, location.partner.position?.accuracyM ?: 0f)
        }

    /** The mode that a trip started now would go back to; null when I share only trips. */
    val modeAfterTrip: ShareMode? get() = location.me.modeAt(now).takeIf { it != ShareMode.OnMyWay }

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
        private val here = MutableStateFlow<DeviceFix?>(null)
        private val notes = Channel<LocationNote>(Channel.BUFFERED)
        val note: Flow<LocationNote> = notes.receiveAsFlow()

        val state: StateFlow<MapUiState> =
            combine(
                location.state,
                people.people,
                device.permission,
                ticks(clock),
                combine(busy, here, ::Pair),
            ) { where, both, permission, now, (isBusy, fix) ->
                MapUiState(where != null, where ?: LocationState(), both, permission, now, isBusy, fix)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MapUiState())

        /** Follows the server and this phone for as long as the map is on screen; the caller cancels it. */
        @OptIn(ExperimentalCoroutinesApi::class)
        suspend fun watch() =
            coroutineScope {
                device.recheck()
                launch {
                    device.permission
                        .map { it.access }
                        .distinctUntilChanged()
                        .flatMapLatest { device.fixes(FixRequest(LOOK_MS, exact = true)) }
                        .collect { here.value = it }
                }
                location.watch()
            }

        fun startTrip() = act { trip.start() }

        fun stopTrip() = act { trip.stop() }

        fun pause(paused: Boolean) = act { location.pause(paused) }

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
            const val LOOK_MS = 10_000L
        }
    }
