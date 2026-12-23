package com.hypergrapher.flove.core.testing

import com.hypergrapher.flove.core.model.calendar.Attendees
import com.hypergrapher.flove.core.model.calendar.CalendarEvent
import com.hypergrapher.flove.core.model.calendar.EventAnswer
import com.hypergrapher.flove.core.model.calendar.EventAnswerState
import com.hypergrapher.flove.core.model.calendar.EventDraft
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.EventOccurrence
import com.hypergrapher.flove.core.model.calendar.EventSnapshot
import com.hypergrapher.flove.core.model.calendar.HiddenEvent
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.calendar.Recurrence
import com.hypergrapher.flove.core.network.CalendarDataSource
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * An in-memory calendar for the repository and screen tests. Recurrence is expanded the way the server does it:
 * weekly on the same weekday, monthly and yearly on the same day (clamped to the month's last day).
 */
class FakeCalendarDataSource(
    private val zone: ZoneId = ZoneId.of("Europe/Berlin"),
    var now: Instant = Instant.parse("2026-12-21T10:00:00Z"),
) : CalendarDataSource {
    /** Every event by id, with the caller's answer in [CalendarEvent.myResponse] and the partner's beside it. */
    val events = linkedMapOf<String, EventSnapshot>()

    /** The names of the calls, in order, so tests can check what was sent. */
    val calls = mutableListOf<String>()
    var error: Throwable? = null

    /** The ranges asked for by [occurrences], in order. */
    val ranges = mutableListOf<Pair<LocalDate, LocalDate>>()
    var birthday: LocalDate? = null
    var createdBy = "me"
    private var counter = 0

    private fun failIfSet() {
        error?.let { throw it }
    }

    /** Adds an event as if the partner had planned it (or the couple's automatic events). */
    fun seed(snapshot: EventSnapshot) {
        events[snapshot.event.id] = snapshot
    }

    /** The partner's answer to an event, as the server would show it. */
    fun partnerAnswers(
        id: String,
        answer: EventAnswer?,
    ) {
        val snapshot = events.getValue(id)
        events[id] = snapshot.copy(event = snapshot.event.copy(partnerResponse = answer))
    }

    override suspend fun occurrences(
        from: LocalDate,
        to: LocalDate,
    ): List<EventOccurrence> {
        failIfSet()
        calls += "occurrences"
        ranges += from to to
        return events.values
            .filterNot { it.event.hidden }
            .flatMap { snapshot -> expand(snapshot, from, to) }
            .sortedWith(compareBy({ it.day }, { it.startsAt }))
    }

    private fun expand(
        snapshot: EventSnapshot,
        from: LocalDate,
        to: LocalDate,
    ): List<EventOccurrence> {
        val base = snapshot.startsAt.atZone(zone)
        val baseDay = base.toLocalDate()
        val duration = snapshot.endsAt?.let { Duration.between(snapshot.startsAt, it) }
        val result = mutableListOf<EventOccurrence>()
        val count = if (snapshot.event.recurrence == Recurrence.None) 1 else MAX_OCCURRENCES
        for (k in 0 until count) {
            val day = occurrenceDay(snapshot.event.recurrence, baseDay, k)
            if (day.isAfter(to)) break
            if (!day.isBefore(from)) {
                val start = day.atTime(base.toLocalTime()).atZone(zone).toInstant()
                result += EventOccurrence(snapshot.event, day, start, duration?.let { start.plus(it) })
            }
        }
        return result
    }

    private fun occurrenceDay(
        recurrence: Recurrence,
        baseDay: LocalDate,
        k: Int,
    ): LocalDate =
        when (recurrence) {
            Recurrence.None -> baseDay
            Recurrence.Weekly -> baseDay.plusWeeks(k.toLong())
            Recurrence.Monthly -> baseDay.plusMonths(k.toLong())
            Recurrence.Yearly -> baseDay.plusYears(k.toLong())
        }

    override suspend fun event(id: String): EventSnapshot {
        failIfSet()
        calls += "event"
        return checkNotNull(events[id]) { "FLOVE:NOT_FOUND" }
    }

    override suspend fun answerStates(): List<EventAnswerState> {
        failIfSet()
        calls += "answerStates"
        return events.values
            .filterNot { it.event.hidden }
            .map { EventAnswerState(it.event.id, it.event.createdBy, it.event.who, it.startsAt, it.event.myResponse) }
    }

    override suspend fun nextTogether(): NextTogether? {
        failIfSet()
        calls += "nextTogether"
        return events.values
            .filter { it.event.together && !it.event.hidden && !it.startsAt.isBefore(now) }
            .minByOrNull { it.startsAt }
            ?.let { NextTogether(it.event.id, it.event.title, it.event.kind, it.event.allDay, it.startsAt, it.endsAt) }
    }

    override suspend fun create(draft: EventDraft): String {
        failIfSet()
        calls += "create"
        val id = "event-${++counter}"
        events[id] = draft.toSnapshot(id, createdBy, responseOf = null)
        return id
    }

    override suspend fun update(
        id: String,
        draft: EventDraft,
    ) {
        failIfSet()
        calls += "update"
        val old = events.getValue(id)
        events[id] = draft.toSnapshot(id, old.event.createdBy, responseOf = old.event)
    }

    override suspend fun delete(id: String) {
        failIfSet()
        calls += "delete"
        events.remove(id)
    }

    override suspend fun respond(
        id: String,
        answer: EventAnswer,
    ) {
        failIfSet()
        calls += "respond"
        val snapshot = events.getValue(id)
        events[id] = snapshot.copy(event = snapshot.event.copy(myResponse = answer))
    }

    override suspend fun setHidden(
        id: String,
        hidden: Boolean,
    ) {
        failIfSet()
        calls += "setHidden"
        val snapshot = events.getValue(id)
        events[id] = snapshot.copy(event = snapshot.event.copy(hidden = hidden))
    }

    var hiddenOnes: List<HiddenEvent> = emptyList()

    override suspend fun hiddenEvents(): List<HiddenEvent> = hiddenOnes

    override suspend fun setBirthday(day: LocalDate?) {
        failIfSet()
        calls += "setBirthday"
        birthday = day
    }

    private fun EventDraft.toSnapshot(
        id: String,
        creator: String?,
        responseOf: CalendarEvent?,
    ) = EventSnapshot(
        event =
            CalendarEvent(
                id = id,
                title = cleanTitle,
                notes = cleanNotes,
                kind = kind,
                allDay = allDay,
                together = together,
                recurrence = recurrence,
                who = who,
                reminders = reminders,
                auto = false,
                personId = null,
                createdBy = creator,
                hidden = false,
                myResponse = responseOf?.myResponse,
                partnerResponse = responseOf?.partnerResponse,
            ),
        startsAt = startsAt,
        endsAt = if (allDay) null else endsAt,
    )

    private companion object {
        const val MAX_OCCURRENCES = 2000
    }
}

/** A plan of the caller's own, for tests that need one without a sender. */
fun calendarEvent(
    id: String,
    title: String = "Dinner",
    createdBy: String? = "me",
    who: Attendees = Attendees.Both,
    together: Boolean = false,
    recurrence: Recurrence = Recurrence.None,
    auto: Boolean = false,
) = CalendarEvent(
    id = id,
    title = title,
    notes = null,
    kind = EventKind.Date,
    allDay = false,
    together = together,
    recurrence = recurrence,
    who = who,
    reminders = emptyList(),
    auto = auto,
    personId = null,
    createdBy = createdBy,
    hidden = false,
    myResponse = null,
    partnerResponse = null,
)
