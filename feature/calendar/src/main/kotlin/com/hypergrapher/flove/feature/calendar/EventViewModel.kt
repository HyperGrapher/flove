package com.hypergrapher.flove.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.CalendarRepository
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.model.calendar.EventAnswer
import com.hypergrapher.flove.core.model.calendar.EventSnapshot
import com.hypergrapher.flove.core.model.feed.CoupleDay
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * One event as its detail shows it. [event] is null until it is fetched; [notFound] means the partner or I deleted it.
 */
data class EventUiState(
    val loaded: Boolean = false,
    val notFound: Boolean = false,
    val failed: Boolean = false,
    val event: EventSnapshot? = null,
    val zone: ZoneId = ZoneId.systemDefault(),
    val myId: String? = null,
    val myInitial: String = "",
    val partnerName: String = "",
    val partnerInitial: String = "",
    val busy: Boolean = false,
    val actionFailed: FloveError? = null,
)

/** The event detail: its facts, the Yes / Maybe / No answers and, for the creator, changing or deleting it. */
@HiltViewModel(assistedFactory = EventViewModel.Factory::class)
class EventViewModel
    @AssistedInject
    constructor(
        @Assisted private val eventId: String,
        private val calendar: CalendarRepository,
        couples: CoupleRepository,
        profiles: ProfileRepository,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(eventId: String): EventViewModel
        }

        private val zone: StateFlow<ZoneId> =
            couples
                .observe()
                .map { snapshot -> CoupleDay.zoneOf(snapshot?.couple?.timezone) }
                .stateIn(viewModelScope, SharingStarted.Eagerly, ZoneId.systemDefault())

        private val busy = MutableStateFlow(false)
        private val actionFailure = MutableStateFlow<FloveError?>(null)

        /** The event is read again whenever the couple's calendar changes (an answer, an edit, a delete). */
        private val fetched: Flow<Outcome<EventSnapshot>> = calendar.changes.mapLatest { calendar.event(eventId) }

        private data class People(
            val myId: String?,
            val myName: String,
            val partnerName: String,
        )

        private val people: Flow<People> =
            combine(profiles.observeMe(), profiles.observePartner()) { me, partner ->
                People(me?.id, me?.displayName.orEmpty(), partner?.displayName.orEmpty())
            }

        val state: StateFlow<EventUiState> =
            combine(fetched, zone, people, busy, actionFailure) { result, zone, people, busy, failure ->
                val error = (result as? Outcome.Failure)?.error
                EventUiState(
                    loaded = result is Outcome.Success,
                    notFound = error == FloveError.NotFound,
                    failed = error != null && error != FloveError.NotFound,
                    event = (result as? Outcome.Success)?.value,
                    zone = zone,
                    myId = people.myId,
                    myInitial = initialOf(people.myName),
                    partnerName = people.partnerName,
                    partnerInitial = initialOf(people.partnerName),
                    busy = busy,
                    actionFailed = failure,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), EventUiState())

        /** My answer to an event the partner planned. */
        fun respond(answer: EventAnswer) {
            viewModelScope.launch { act { calendar.respond(eventId, answer) } }
        }

        /** Deletes the event (its creator only). [onDone] runs once it is gone, so the screen can close. */
        fun delete(onDone: () -> Unit) {
            viewModelScope.launch {
                if (act { calendar.delete(eventId) }) onDone()
            }
        }

        /** Hides an automatic event (a birthday or the anniversary) for both of us; [onDone] closes the detail. */
        fun hide(onDone: () -> Unit) {
            viewModelScope.launch {
                if (act { calendar.setHidden(eventId, hidden = true) }) onDone()
            }
        }

        fun retry() {
            viewModelScope.launch { calendar.refresh() }
        }

        fun clearFailure() {
            actionFailure.value = null
        }

        /** Runs a write with the busy flag on; a failure is kept for the screen to show. True when it succeeded. */
        private suspend fun act(write: suspend () -> Outcome<*>): Boolean {
            busy.value = true
            val result = write()
            busy.value = false
            actionFailure.value = (result as? Outcome.Failure)?.error
            return result is Outcome.Success
        }

        private fun initialOf(name: String): String =
            name
                .trim()
                .firstOrNull()
                ?.uppercaseChar()
                ?.toString()
                .orEmpty()

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
