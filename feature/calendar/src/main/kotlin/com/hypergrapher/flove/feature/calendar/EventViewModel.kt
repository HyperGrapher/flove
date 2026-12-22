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
import com.hypergrapher.flove.core.model.calendar.OccurrenceTimes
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
import java.time.LocalDate
import java.time.ZoneId

/**
 * One event as its detail shows it. [event] is null until it is fetched; [notFound] means the partner or I deleted it.
 */
data class EventUiState(
    val loaded: Boolean = false,
    val notFound: Boolean = false,
    val failed: Boolean = false,
    val event: EventSnapshot? = null,
    /** When the occurrence shown starts and ends (H1). */
    val times: OccurrenceTimes? = null,
    val zone: ZoneId = ZoneId.systemDefault(),
    val myId: String? = null,
    val myName: String = "",
    val myInitial: String = "",
    val partnerName: String = "",
    val partnerInitial: String = "",
    val busy: Boolean = false,
    val actionFailed: FloveError? = null,
) {
    val names: CoupleNames get() = CoupleNames(myId, myName, partnerName)
}

/** The event detail: its facts, the Yes / Maybe / No answers and, for the creator, changing or deleting it. */
@HiltViewModel(assistedFactory = EventViewModel.Factory::class)
class EventViewModel
    @AssistedInject
    constructor(
        @Assisted("eventId") private val eventId: String,
        @Assisted("occurrence") occurrence: String?,
        private val calendar: CalendarRepository,
        couples: CoupleRepository,
        profiles: ProfileRepository,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(
                @Assisted("eventId") eventId: String,
                @Assisted("occurrence") occurrence: String?,
            ): EventViewModel
        }

        /** The day the link named, or null (a feed row, an old link). A day that does not parse counts as none. */
        private val day: LocalDate? = occurrence?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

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
                    times = (result as? Outcome.Success)?.value?.shownTimes(day, zone),
                    zone = zone,
                    myId = people.myId,
                    myName = people.myName,
                    myInitial = initialOf(people.myName),
                    partnerName = people.partnerName,
                    partnerInitial = initialOf(people.partnerName),
                    busy = busy,
                    actionFailed = failure,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), EventUiState())

        /** My answer to an event the partner planned. */
        fun respond(answer: EventAnswer) {
            write { calendar.respond(eventId, answer) }
        }

        /** Deletes the event (its creator only). [onDone] runs once it is gone, so the screen can close. */
        fun delete(onDone: () -> Unit) {
            write(onDone) { calendar.delete(eventId) }
        }

        /** Hides an automatic event (a birthday or the anniversary) for both of us; [onDone] closes the detail. */
        fun hide(onDone: () -> Unit) {
            write(onDone) { calendar.setHidden(eventId, hidden = true) }
        }

        fun retry() {
            viewModelScope.launch { calendar.refresh() }
        }

        /**
         * Runs one write at a time (L13) with the busy flag on. A failure is kept for the screen to show until the next
         * action (M5); [onDone] runs after a success.
         */
        private fun write(
            onDone: () -> Unit = {},
            action: suspend () -> Outcome<*>,
        ) {
            if (busy.value) return
            busy.value = true
            actionFailure.value = null
            viewModelScope.launch {
                val result = action()
                busy.value = false
                actionFailure.value = (result as? Outcome.Failure)?.error
                if (result is Outcome.Success) onDone()
            }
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
