package com.hypergrapher.flove.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.CalendarRepository
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.model.calendar.Attendees
import com.hypergrapher.flove.core.model.calendar.EventDraft
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.EventSnapshot
import com.hypergrapher.flove.core.model.calendar.PICKABLE_EVENT_KINDS
import com.hypergrapher.flove.core.model.calendar.Recurrence
import com.hypergrapher.flove.core.model.calendar.defaultStart
import com.hypergrapher.flove.core.model.feed.CoupleDay
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What the editor holds. The times are instants; the screen shows them in the couple's time zone. */
data class EditorForm(
    val title: String = "",
    val notes: String = "",
    val allDay: Boolean = false,
    val startsAt: Instant,
    val endsAt: Instant? = null,
    val kind: EventKind = EventKind.Plan,
    val together: Boolean = false,
    val who: Attendees = Attendees.Both,
    val recurrence: Recurrence = Recurrence.None,
    val reminders: List<Int> = emptyList(),
) {
    fun toDraft(): EventDraft =
        EventDraft(
            title = title,
            notes = notes,
            allDay = allDay,
            startsAt = startsAt,
            endsAt = if (allDay) null else endsAt,
            kind = kind,
            together = together,
            recurrence = recurrence,
            who = who,
            reminders = reminders,
        )
}

data class EventEditorUiState(
    val loaded: Boolean = false,
    val notFound: Boolean = false,
    val failed: Boolean = false,
    val editing: Boolean = false,
    val zone: ZoneId = ZoneId.systemDefault(),
    val form: EditorForm? = null,
    val partnerName: String = "",
    /** Set by the first save: from then on an empty title and the other problems are shown as well. */
    val showProblems: Boolean = false,
    val saving: Boolean = false,
    val saveFailed: FloveError? = null,
)

/**
 * The event editor: a new event (with the presets of Reveal's "Make it a date") or an existing one. The end keeps its
 * distance from the start when the start moves. Saving checks [EventDraft.problems] first; the server checks again.
 */
@HiltViewModel(assistedFactory = EventEditorViewModel.Factory::class)
class EventEditorViewModel
    @AssistedInject
    constructor(
        @Assisted("eventId") private val eventId: String?,
        @Assisted("presetKind") private val presetKind: String?,
        @Assisted private val presetTogether: Boolean,
        private val calendar: CalendarRepository,
        private val couples: CoupleRepository,
        private val profiles: ProfileRepository,
        private val clock: Clock,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(
                @Assisted("eventId") eventId: String?,
                @Assisted("presetKind") presetKind: String?,
                presetTogether: Boolean,
            ): EventEditorViewModel
        }

        private val mutable = MutableStateFlow(EventEditorUiState())
        val state: StateFlow<EventEditorUiState> = mutable.asStateFlow()

        private val zone: ZoneId get() = mutable.value.zone

        init {
            viewModelScope.launch {
                profiles.observePartner().collect { partner ->
                    mutable.update { it.copy(partnerName = partner?.displayName.orEmpty()) }
                }
            }
            viewModelScope.launch {
                val zone =
                    CoupleDay.zoneOf(
                        couples
                            .observe()
                            .filterNotNull()
                            .first()
                            .couple.timezone,
                    )
                if (eventId == null) {
                    mutable.update {
                        it.copy(
                            loaded = true,
                            zone = zone,
                            form =
                                EditorForm(
                                    startsAt = defaultStart(clock.now(), zone),
                                    kind = presetKindOrPlan(),
                                    together = presetTogether,
                                ),
                        )
                    }
                } else {
                    when (val result = calendar.event(eventId)) {
                        is Outcome.Success -> {
                            mutable.update {
                                it.copy(loaded = true, editing = true, zone = zone, form = result.value.toForm())
                            }
                        }

                        is Outcome.Failure -> {
                            mutable.update {
                                it.copy(
                                    zone = zone,
                                    notFound = result.error == FloveError.NotFound,
                                    failed = result.error != FloveError.NotFound,
                                )
                            }
                        }
                    }
                }
            }
        }

        private fun presetKindOrPlan(): EventKind =
            EventKind.fromKey(presetKind).takeIf { it in PICKABLE_EVENT_KINDS } ?: EventKind.Plan

        private fun edit(transform: (EditorForm) -> EditorForm) {
            mutable.update { state -> state.form?.let { state.copy(form = transform(it)) } ?: state }
        }

        fun setTitle(value: String) = edit { it.copy(title = value) }

        fun setNotes(value: String) = edit { it.copy(notes = value) }

        fun setAllDay(on: Boolean) =
            edit { form ->
                val day = form.startsAt.atZone(zone).toLocalDate()
                if (on) {
                    form.copy(allDay = true, startsAt = day.atStartOfDay(zone).toInstant(), endsAt = null)
                } else {
                    form.copy(
                        allDay = false,
                        startsAt = day.atStartOfDay(zone).plusMinutes(DEFAULT_START_MINUTES.toLong()).toInstant(),
                    )
                }
            }

        /** A new day for the start: the time of day stays, and the end moves with it. */
        fun setDay(day: LocalDate) =
            edit { form ->
                val start =
                    if (form.allDay) {
                        day.atStartOfDay(zone).toInstant()
                    } else {
                        day.atStartOfDay(zone).plusMinutes(minutesOfDay(form.startsAt, zone).toLong()).toInstant()
                    }
                form.movedStart(start)
            }

        /** A new time for the start, in minutes from midnight in the couple's time zone. */
        fun setStartMinutes(minutes: Int) =
            edit { form ->
                val day = form.startsAt.atZone(zone).toLocalDate()
                form.movedStart(day.atStartOfDay(zone).plusMinutes(minutes.toLong()).toInstant())
            }

        fun setEndEnabled(on: Boolean) =
            edit { form ->
                if (on) form.copy(endsAt = form.startsAt.plus(DEFAULT_DURATION)) else form.copy(endsAt = null)
            }

        fun setEndDay(day: LocalDate) =
            edit { form ->
                val end = form.endsAt ?: return@edit form
                form.copy(endsAt = day.atStartOfDay(zone).plusMinutes(minutesOfDay(end, zone).toLong()).toInstant())
            }

        fun setEndMinutes(minutes: Int) =
            edit { form ->
                val end = form.endsAt ?: return@edit form
                val day = end.atZone(zone).toLocalDate()
                form.copy(endsAt = day.atStartOfDay(zone).plusMinutes(minutes.toLong()).toInstant())
            }

        fun setKind(kind: EventKind) = edit { it.copy(kind = kind) }

        fun setTogether(on: Boolean) = edit { it.copy(together = on) }

        fun setWho(who: Attendees) = edit { it.copy(who = who) }

        fun setRecurrence(recurrence: Recurrence) = edit { it.copy(recurrence = recurrence) }

        fun toggleReminder(minutes: Int) =
            edit { form ->
                val reminders = if (minutes in form.reminders) form.reminders - minutes else form.reminders + minutes
                form.copy(reminders = reminders.sorted())
            }

        /** Saves the event (created or updated); [onDone] runs once the server has it. */
        fun save(onDone: () -> Unit) {
            val form = mutable.value.form ?: return
            mutable.update { it.copy(showProblems = true) }
            if (form.toDraft().problems().isNotEmpty()) return
            viewModelScope.launch {
                mutable.update { it.copy(saving = true, saveFailed = null) }
                val draft = form.toDraft()
                val result: Outcome<*> =
                    if (eventId ==
                        null
                    ) {
                        calendar.create(draft)
                    } else {
                        calendar.update(eventId, draft)
                    }
                mutable.update { it.copy(saving = false, saveFailed = (result as? Outcome.Failure)?.error) }
                if (result is Outcome.Success) onDone()
            }
        }

        private fun EditorForm.movedStart(newStart: Instant): EditorForm {
            val shift = Duration.between(startsAt, newStart)
            return copy(startsAt = newStart, endsAt = endsAt?.plus(shift))
        }

        private fun EventSnapshot.toForm(): EditorForm =
            EditorForm(
                title = event.title,
                notes = event.notes.orEmpty(),
                allDay = event.allDay,
                startsAt = startsAt,
                endsAt = if (event.allDay) null else endsAt,
                kind = event.kind,
                together = event.together,
                who = event.who,
                recurrence = event.recurrence,
                reminders = event.reminders,
            )

        private companion object {
            const val DEFAULT_START_MINUTES = 19 * 60
            val DEFAULT_DURATION: Duration = Duration.ofHours(1)
        }
    }
