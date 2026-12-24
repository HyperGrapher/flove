package com.hypergrapher.flove.feature.location

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.data.LocationRepository
import com.hypergrapher.flove.core.data.PremiumRepository
import com.hypergrapher.flove.core.location.DeviceLocation
import com.hypergrapher.flove.core.location.LocationAccess
import com.hypergrapher.flove.core.location.LocationPermission
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.model.location.LocationWish
import com.hypergrapher.flove.core.model.location.Place
import com.hypergrapher.flove.core.model.location.ShareMode
import com.hypergrapher.flove.core.network.PlaceDraft
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

data class LocationUiState(
    val loaded: Boolean = false,
    /** The first answer did not come (offline on a new phone). */
    val failed: Boolean = false,
    val premium: Boolean = false,
    val location: LocationState = LocationState(),
    val people: GamePeople = GamePeople(),
    val permission: LocationPermission = LocationPermission(),
    val now: Instant = Instant.EPOCH,
    val busy: Boolean = false,
) {
    /** What I stopped and the server has not heard yet; not while the call is still on its way. */
    val waiting: LocationWish.Kind? get() = location.waiting.takeIf { !busy }

    /** I said yes, but the phone does not let Flove see where I am. */
    val blind: Boolean get() = location.me.consented && permission.access == LocationAccess.None

    /** I chose "always", and this phone only lets Flove look while it is open. */
    val alwaysAsleep: Boolean
        get() = location.me.consented && !blind && !permission.always && location.me.modeAt(now) == ShareMode.Always

    /** My partner chose places to hear about me, and this phone cannot notice them. */
    val placesAsleep: Boolean
        get() =
            location.sharing.bothSaidYes && location.placesEnabled && !permission.placesWork &&
                location.watch.isNotEmpty()
}

/** "Only when you both say yes" (docs/design/06-location.md §2). */
@HiltViewModel
class LocationViewModel
    @Inject
    constructor(
        private val location: LocationRepository,
        private val device: DeviceLocation,
        private val clock: Clock,
        premium: PremiumRepository,
        people: GamePeopleSource,
    ) : ViewModel() {
        private val busy = MutableStateFlow(false)
        private val failed = MutableStateFlow(false)
        private val notes = Channel<LocationNote>(Channel.BUFFERED)
        val note: Flow<LocationNote> = notes.receiveAsFlow()

        private data class Work(
            val busy: Boolean,
            val failed: Boolean,
            val now: Instant,
        )

        val state: StateFlow<LocationUiState> =
            combine(
                location.state,
                premium.state.map { it.isPremium },
                people.people,
                device.permission,
                combine(busy, failed, ticks(clock), ::Work),
            ) { where, isPremium, both, permission, work ->
                LocationUiState(
                    loaded = where != null,
                    failed = where == null && work.failed,
                    premium = isPremium,
                    location = where ?: LocationState(),
                    people = both,
                    permission = permission,
                    now = work.now,
                    busy = work.busy,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), LocationUiState())

        init {
            refresh()
        }

        fun refresh() {
            viewModelScope.launch { failed.value = location.refresh() is Outcome.Failure }
        }

        /** The screen is in front again, maybe from the settings. */
        fun onResume() {
            device.recheck()
        }

        fun sayYes() = act { location.setConsent(true) }

        /** Not now, or no longer: both delete my position. */
        fun sayNo() = act { location.setConsent(false) }

        fun setMode(mode: ShareMode) = act { location.setConsent(true, mode) }

        /** After "Always share" was explained and asked for: only a phone that may do it switches over. */
        fun onAlwaysAnswer() {
            device.recheck()
            if (device.permission.value.always) {
                setMode(ShareMode.Always)
            } else {
                viewModelScope.launch { notes.send(LocationNote.NeedsAllTheTime) }
            }
        }

        fun pause(paused: Boolean) = act { location.pause(paused) }

        fun remind() = act(LocationNote.Asked) { location.ask() }

        fun switchPlace(
            place: Place,
            on: Boolean,
        ) = act {
            val draft = PlaceDraft(place.name, place.picture, place.point, place.radiusM, on)
            location.savePlace(place.id, draft)
        }

        /** After a permission dialog: the places are set up with what the phone may do now. */
        fun onPermissionAnswer() {
            device.recheck()
            refresh()
        }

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

/** The time, every quarter of a minute, for "2 min ago". */
internal fun ticks(clock: Clock): Flow<Instant> =
    flow {
        while (true) {
            emit(clock.now())
            delay(TICK_MS)
        }
    }

private const val TICK_MS = 15_000L
