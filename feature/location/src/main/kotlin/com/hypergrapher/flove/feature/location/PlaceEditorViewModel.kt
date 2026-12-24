package com.hypergrapher.flove.feature.location

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.data.LocationRepository
import com.hypergrapher.flove.core.location.DeviceLocation
import com.hypergrapher.flove.core.model.location.GeoMath
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.location.Place
import com.hypergrapher.flove.core.model.location.PlaceIcon
import com.hypergrapher.flove.core.network.PlaceDraft
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlaceEditorUiState(
    val loaded: Boolean = false,
    val editing: Boolean = false,
    val name: String = "",
    val icon: PlaceIcon = PlaceIcon.Home,
    val radiusM: Int = Place.DEFAULT_RADIUS_M,
    val active: Boolean = true,
    /** Where the place is: exact, and changed only by a finger or "Where I am now" (review M20 M6). */
    val point: GeoPoint? = null,
    /** Where the pin starts, or where "Use where I am now" sends it; the map takes it from there. */
    val jumpTo: GeoPoint? = null,
    /** The street under the pin, offered as a name. */
    val suggestion: String? = null,
    val partnerName: String = "",
    val nameMissing: Boolean = false,
    val locating: Boolean = false,
    val busy: Boolean = false,
    val dirty: Boolean = false,
)

/** A place of mine that tells me about my partner: where and how big (docs/design/06-location.md §4). */
@HiltViewModel(assistedFactory = PlaceEditorViewModel.Factory::class)
class PlaceEditorViewModel
    @AssistedInject
    constructor(
        @Assisted private val placeId: String?,
        private val location: LocationRepository,
        private val device: DeviceLocation,
        private val people: GamePeopleSource,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(placeId: String?): PlaceEditorViewModel
        }

        private val mutable = MutableStateFlow(PlaceEditorUiState(editing = placeId != null))
        val state: StateFlow<PlaceEditorUiState> = mutable.asStateFlow()
        private val notes = Channel<LocationNote>(Channel.BUFFERED)
        val note: Flow<LocationNote> = notes.receiveAsFlow()
        private var naming: Job? = null
        private var named: GeoPoint? = null

        /** I chose the spot myself, so a late answer of the phone does not move it. */
        private var placed = false

        init {
            viewModelScope.launch {
                people.people.collect { both -> mutable.update { it.copy(partnerName = both.partnerName) } }
            }
            viewModelScope.launch { open() }
        }

        private suspend fun open() {
            val known = location.state.first { it != null }
            val place = known?.places?.firstOrNull { it.id == placeId }
            if (place != null) {
                mutable.update {
                    it.copy(
                        loaded = true,
                        name = place.name,
                        icon = place.picture,
                        radiusM = place.radiusM,
                        active = place.active,
                        point = place.point,
                        jumpTo = place.point,
                    )
                }
                return
            }
            val start = known?.me?.position ?: known?.partner?.position
            mutable.update { it.copy(loaded = true, point = start?.point, jumpTo = start?.point) }
            // most places are added while standing in them
            val fix = device.current() ?: return
            // a name typed meanwhile stays; only a spot chosen meanwhile does too
            if (!placed) mutable.update { it.copy(point = fix.point, jumpTo = fix.point) }
        }

        fun setName(name: String) =
            mutable.update { it.copy(name = name.take(Place.NAME_MAX), nameMissing = false, dirty = true) }

        /** The picture; a name nobody typed follows it ([names] are what the pictures are called). */
        fun setIcon(
            icon: PlaceIcon,
            names: Map<PlaceIcon, String>,
        ) = mutable.update {
            val follows = it.name.isBlank() || it.name in names.values
            val name = if (follows && icon != PlaceIcon.Pin) names[icon].orEmpty() else it.name
            it.copy(icon = icon, name = name, nameMissing = false, dirty = true)
        }

        fun setRadius(radiusM: Int) = mutable.update { it.copy(radiusM = radiusM, dirty = true) }

        /** The map came to rest: looks up what is there, a moment later and only for a new spot. */
        fun onRest(point: GeoPoint) {
            if (named?.let { GeoMath.metres(it, point) < SAME_SPOT_M } == true) return
            naming?.cancel()
            naming =
                viewModelScope.launch {
                    delay(NAME_AFTER_MS)
                    named = point
                    val name = device.nameOf(point)
                    mutable.update { it.copy(suggestion = name?.take(Place.NAME_MAX)) }
                }
        }

        /** A finger moved the map; its own flights are not a change. */
        fun onDragged(to: GeoPoint) {
            placed = true
            mutable.update { it.copy(point = to, dirty = true) }
        }

        fun useWhereIAm() {
            if (state.value.locating) return
            mutable.update { it.copy(locating = true) }
            viewModelScope.launch {
                val fix = device.current()
                mutable.update { it.copy(locating = false) }
                if (fix == null) {
                    notes.send(LocationNote.NoFix)
                } else {
                    placed = true
                    mutable.update { it.copy(point = fix.point, jumpTo = fix.point, dirty = true) }
                }
            }
        }

        /** The map went there. */
        fun jumped() = mutable.update { it.copy(jumpTo = null) }

        fun save(onDone: () -> Unit) {
            val form = state.value
            val point = form.point ?: return
            val name = form.name.trim()
            if (name.isEmpty()) {
                mutable.update { it.copy(nameMissing = true) }
                return
            }
            val draft = PlaceDraft(name, form.icon, point, form.radiusM, form.active)
            write(onDone) { location.savePlace(placeId, draft) }
        }

        fun delete(onDone: () -> Unit) {
            val id = placeId ?: return
            write(onDone) { location.deletePlace(id) }
        }

        private fun write(
            onDone: () -> Unit,
            call: suspend () -> Outcome<*>,
        ) {
            if (state.value.busy) return
            mutable.update { it.copy(busy = true) }
            viewModelScope.launch {
                val result = call()
                mutable.update { it.copy(busy = false) }
                LocationNote.of(result)?.let { notes.send(it) } ?: onDone()
            }
        }

        private companion object {
            const val NAME_AFTER_MS = 700L
            const val SAME_SPOT_M = 15.0
        }
    }
