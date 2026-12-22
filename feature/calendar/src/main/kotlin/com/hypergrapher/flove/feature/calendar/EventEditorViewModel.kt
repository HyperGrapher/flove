package com.hypergrapher.flove.feature.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.CalendarRepository
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.model.calendar.Attendees
import com.hypergrapher.flove.core.model.calendar.EVENT_NOTES_MAX
import com.hypergrapher.flove.core.model.calendar.EVENT_TITLE_MAX
import com.hypergrapher.flove.core.model.calendar.EventDraft
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.EventSnapshot
import com.hypergrapher.flove.core.model.calendar.PICKABLE_EVENT_KINDS
import com.hypergrapher.flove.core.model.calendar.Recurrence
import com.hypergrapher.flove.core.model.calendar.atMinutes
import com.hypergrapher.flove.core.model.calendar.defaultStart
import com.hypergrapher.flove.core.model.calendar.reminderOffsets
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
    val together: Boolean = true,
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
    /** Something was changed since the form opened: Back asks first (M4). */
    val dirty: Boolean = false,
    /** "Discard this event?" is showing. */
    val askDiscard: Boolean = false,
)

/**
 * The event editor: a new event (with the presets of Reveal's "Make it a date") or an existing one. The end keeps its
 * distance from the start when the start moves. "We'll be together" on means both of us, off means one of us. The form
 * is kept in [SavedStateHandle], so it survives the app being stopped (M4, D-176). Saving checks [EventDraft.problems]
 * first; the server checks again. The many functions are one screen's intents (each field, save, leave); splitting
 * them would only move the shared form state.
 */
@Suppress("TooManyFunctions")
@HiltViewModel(assistedFactory = EventEditorViewModel.Factory::class)
class EventEditorViewModel
    @AssistedInject
    constructor(
        @Assisted("eventId") private val eventId: String?,
        @Assisted("presetKind") private val presetKind: String?,
        @Assisted private val presetTogether: Boolean,
        @Assisted("presetNotes") private val presetNotes: String?,
        @Assisted("presetTitle") private val presetTitle: String?,
        private val saved: SavedStateHandle,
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
                @Assisted("presetNotes") presetNotes: String?,
                @Assisted("presetTitle") presetTitle: String?,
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
                val restored = restoredForm()
                if (restored != null) {
                    mutable.update {
                        it.copy(
                            loaded = true,
                            editing = eventId != null,
                            zone = zone,
                            form = restored,
                            dirty = true,
                        )
                    }
                } else if (eventId == null) {
                    mutable.update {
                        it.copy(
                            loaded = true,
                            zone = zone,
                            form =
                                EditorForm(
                                    title = presetTitle.orEmpty().take(EVENT_TITLE_MAX),
                                    startsAt = defaultStart(clock.now(), zone),
                                    kind = presetKindOrPlan(),
                                    together = presetTogether || presetKind == null,
                                    who = Attendees.Both,
                                    notes = presetNotes.orEmpty().take(EVENT_NOTES_MAX),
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
            val form = mutable.value.form ?: return
            val changed = transform(form)
            if (changed == form) return
            keep(changed)
            mutable.update { it.copy(form = changed, dirty = true) }
        }

        private fun keep(form: EditorForm) {
            saved[KEY_TITLE] = form.title
            saved[KEY_NOTES] = form.notes
            saved[KEY_ALL_DAY] = form.allDay
            saved[KEY_START] = form.startsAt.toEpochMilli()
            saved[KEY_END] = form.endsAt?.toEpochMilli()
            saved[KEY_KIND] = form.kind.key
            saved[KEY_TOGETHER] = form.together
            saved[KEY_WHO] = form.who.key
            saved[KEY_RECURRENCE] = form.recurrence.key
            saved[KEY_REMINDERS] = form.reminders.toIntArray()
        }

        /** The form as the saved state left it, or null when nothing was changed before the app was stopped. */
        private fun restoredForm(): EditorForm? {
            val start: Long = saved[KEY_START] ?: return null
            val end: Long? = saved[KEY_END]
            return EditorForm(
                title = saved[KEY_TITLE] ?: "",
                notes = saved[KEY_NOTES] ?: "",
                allDay = saved[KEY_ALL_DAY] ?: false,
                startsAt = Instant.ofEpochMilli(start),
                endsAt = end?.let(Instant::ofEpochMilli),
                kind = EventKind.fromKey(saved[KEY_KIND]),
                together = saved[KEY_TOGETHER] ?: true,
                who = Attendees.fromKey(saved[KEY_WHO]),
                recurrence = Recurrence.fromKey(saved[KEY_RECURRENCE]),
                reminders = saved.get<IntArray>(KEY_REMINDERS)?.toList().orEmpty(),
            )
        }

        /** Back: leaves at once when nothing changed, asks first otherwise (M4). Nothing happens while saving. */
        fun onBack(leave: () -> Unit) {
            val state = mutable.value
            when {
                state.saving -> Unit
                state.dirty -> mutable.update { it.copy(askDiscard = true) }
                else -> leave()
            }
        }

        fun keepEditing() {
            mutable.update { it.copy(askDiscard = false) }
        }

        fun setTitle(value: String) = edit { it.copy(title = value) }

        fun setNotes(value: String) = edit { it.copy(notes = value) }

        fun setAllDay(on: Boolean) =
            edit { form ->
                if (on == form.allDay) return@edit form
                val day = form.startsAt.atZone(zone).toLocalDate()
                // Reminders of the other sort do not apply any more (M1).
                val reminders = form.reminders.filter { it in reminderOffsets(on) }
                if (on) {
                    form.copy(
                        allDay = true,
                        startsAt = day.atStartOfDay(zone).toInstant(),
                        endsAt = null,
                        reminders = reminders,
                    )
                } else {
                    form.copy(
                        allDay = false,
                        startsAt = atMinutes(day, DEFAULT_START_MINUTES, zone),
                        reminders = reminders,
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
                        atMinutes(day, minutesOfDay(form.startsAt, zone), zone)
                    }
                form.movedStart(start)
            }

        /** A new time for the start, in minutes from midnight in the couple's time zone. */
        fun setStartMinutes(minutes: Int) =
            edit { form ->
                val day = form.startsAt.atZone(zone).toLocalDate()
                form.movedStart(atMinutes(day, minutes, zone))
            }

        fun setEndEnabled(on: Boolean) =
            edit { form ->
                if (on) form.copy(endsAt = form.startsAt.plus(DEFAULT_DURATION)) else form.copy(endsAt = null)
            }

        fun setEndDay(day: LocalDate) =
            edit { form ->
                val end = form.endsAt ?: return@edit form
                form.copy(endsAt = atMinutes(day, minutesOfDay(end, zone), zone))
            }

        fun setEndMinutes(minutes: Int) =
            edit { form ->
                val end = form.endsAt ?: return@edit form
                val day = end.atZone(zone).toLocalDate()
                form.copy(endsAt = atMinutes(day, minutes, zone))
            }

        fun setKind(kind: EventKind) = edit { it.copy(kind = kind) }

        /** "We'll be together" is both of us; without it the event is one person's, "Just me" at first. */
        fun setTogether(on: Boolean) =
            edit { form ->
                if (on == form.together) {
                    form
                } else {
                    form.copy(together = on, who = if (on) Attendees.Both else Attendees.Me)
                }
            }

        fun setWho(who: Attendees) =
            edit { form -> if (form.together || who == Attendees.Both) form else form.copy(who = who) }

        fun setRecurrence(recurrence: Recurrence) = edit { it.copy(recurrence = recurrence) }

        fun toggleReminder(minutes: Int) =
            edit { form ->
                val reminders = if (minutes in form.reminders) form.reminders - minutes else form.reminders + minutes
                form.copy(reminders = reminders.sorted())
            }

        /** Saves the event (created or updated); [onDone] runs once the server has it. */
        fun save(onDone: () -> Unit) {
            val form = mutable.value.form ?: return
            if (mutable.value.saving) return
            mutable.update { it.copy(showProblems = true) }
            if (form.toDraft().problems().isNotEmpty()) return
            mutable.update { it.copy(saving = true, saveFailed = null) }
            viewModelScope.launch {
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
            const val KEY_TITLE = "title"
            const val KEY_NOTES = "notes"
            const val KEY_ALL_DAY = "allDay"
            const val KEY_START = "start"
            const val KEY_END = "end"
            const val KEY_KIND = "kind"
            const val KEY_TOGETHER = "together"
            const val KEY_WHO = "who"
            const val KEY_RECURRENCE = "recurrence"
            const val KEY_REMINDERS = "reminders"
            const val DEFAULT_START_MINUTES = 19 * 60
            val DEFAULT_DURATION: Duration = Duration.ofHours(1)
        }
    }
