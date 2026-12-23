package com.hypergrapher.flove.core.network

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
import com.hypergrapher.flove.core.model.calendar.OccurrenceTimes
import com.hypergrapher.flove.core.model.calendar.Recurrence
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import javax.inject.Inject

/** The calendar over the Supabase functions of docs/design/02-backend.md 4.9. */
class SupabaseCalendarDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : CalendarDataSource {
        private val postgrest get() = checkNotNull(supabase.client) { "Backend not configured" }.postgrest

        override suspend fun occurrences(
            from: LocalDate,
            to: LocalDate,
        ): List<EventOccurrence> =
            postgrest
                .rpc(
                    "events_between",
                    buildJsonObject {
                        put("p_from", from.toString())
                        put("p_to", to.toString())
                    },
                ).decodeAs<List<CalendarEventDto>>()
                .map { it.toOccurrence() }

        override suspend fun event(id: String): EventSnapshot =
            postgrest
                .rpc("get_event", buildJsonObject { put("p_id", id) })
                .decodeAs<List<CalendarEventDto>>()
                .first()
                .toSnapshot()

        override suspend fun answerStates(): List<EventAnswerState> =
            postgrest.rpc("event_list").decodeAs<List<EventListDto>>().map { it.toState() }

        override suspend fun nextTogether(): NextTogether? =
            postgrest
                .rpc("next_together")
                .decodeAs<List<NextTogetherDto>>()
                .firstOrNull()
                ?.toModel()

        override suspend fun create(draft: EventDraft): String =
            postgrest
                .rpc("create_event", buildJsonObject { putDraft(draft) })
                .decodeAs<String>()

        override suspend fun update(
            id: String,
            draft: EventDraft,
        ) {
            postgrest.rpc(
                "update_event",
                buildJsonObject {
                    put("p_id", id)
                    putDraft(draft)
                },
            )
        }

        override suspend fun delete(id: String) {
            postgrest.rpc("delete_event", buildJsonObject { put("p_id", id) })
        }

        override suspend fun respond(
            id: String,
            answer: EventAnswer,
        ) {
            postgrest.rpc(
                "respond_event",
                buildJsonObject {
                    put("p_id", id)
                    put("p_status", answer.key)
                },
            )
        }

        override suspend fun setHidden(
            id: String,
            hidden: Boolean,
        ) {
            postgrest.rpc(
                "set_event_hidden",
                buildJsonObject {
                    put("p_id", id)
                    put("p_hidden", hidden)
                },
            )
        }

        override suspend fun hiddenEvents(): List<HiddenEvent> =
            postgrest.rpc("hidden_events").decodeAs<List<HiddenEventDto>>().map { it.toModel() }

        override suspend fun setBirthday(day: LocalDate?) {
            postgrest.rpc(
                "set_birthday",
                buildJsonObject { put("p_day", day?.toString()?.let(::JsonPrimitive) ?: JsonNull) },
            )
        }

        private fun JsonObjectBuilder.putDraft(draft: EventDraft) {
            put("p_title", draft.cleanTitle)
            put("p_notes", draft.cleanNotes?.let(::JsonPrimitive) ?: JsonNull)
            put("p_starts_at", draft.startsAt.toString())
            put("p_ends_at", (draft.endsAt.takeUnless { draft.allDay })?.toString()?.let(::JsonPrimitive) ?: JsonNull)
            put("p_all_day", draft.allDay)
            put("p_kind", draft.kind.key)
            put("p_together", draft.together)
            put("p_recurrence", draft.recurrence.key)
            put("p_who", draft.who.key)
            put("p_reminders", JsonArray(draft.reminders.map { JsonPrimitive(it) }))
        }
    }

/**
 * An event as `events_between` (with an occurrence day) or `get_event` (the base times, `hidden`) returns it. The two
 * functions share the columns, so one row type reads both.
 */
@Serializable
private data class CalendarEventDto(
    @SerialName("event_id") val eventId: String,
    val title: String,
    val notes: String? = null,
    val kind: String,
    @SerialName("all_day") val allDay: Boolean,
    val together: Boolean,
    val recurrence: String,
    val who: String,
    val reminders: List<Int> = emptyList(),
    val auto: Boolean,
    @SerialName("person_id") val personId: String? = null,
    @SerialName("created_by") val createdBy: String? = null,
    val occurrence: String? = null,
    val hidden: Boolean = false,
    @SerialName("starts_at") val startsAt: String,
    @SerialName("ends_at") val endsAt: String? = null,
    @SerialName("my_response") val myResponse: String? = null,
    @SerialName("partner_response") val partnerResponse: String? = null,
    @SerialName("next_starts_at") val nextStartsAt: String? = null,
    @SerialName("next_ends_at") val nextEndsAt: String? = null,
) {
    fun toEvent() =
        CalendarEvent(
            id = eventId,
            title = title,
            notes = notes,
            kind = EventKind.fromKey(kind),
            allDay = allDay,
            together = together,
            recurrence = Recurrence.fromKey(recurrence),
            who = Attendees.fromKey(who),
            reminders = reminders,
            auto = auto,
            personId = personId,
            createdBy = createdBy,
            hidden = hidden,
            myResponse = EventAnswer.fromKey(myResponse),
            partnerResponse = EventAnswer.fromKey(partnerResponse),
        )

    fun toOccurrence(): EventOccurrence {
        val start = parseInstant(startsAt)
        return EventOccurrence(
            event = toEvent(),
            day = LocalDate.parse(checkNotNull(occurrence) { "events_between returns the day" }),
            startsAt = start,
            endsAt = endsAt?.let(::parseInstant),
        )
    }

    fun toSnapshot() =
        EventSnapshot(
            event = toEvent(),
            startsAt = parseInstant(startsAt),
            endsAt = endsAt?.let(::parseInstant),
            next = nextStartsAt?.let { OccurrenceTimes(parseInstant(it), nextEndsAt?.let(::parseInstant)) },
        )
}

/** One row of `hidden_events`; [day] is in the couple's time zone. */
@Serializable
private data class HiddenEventDto(
    val id: String,
    val kind: String,
    val title: String,
    @SerialName("person_id") val personId: String? = null,
    val day: String,
) {
    fun toModel() = HiddenEvent(id, EventKind.fromKey(kind), title, personId, LocalDate.parse(day))
}

/** One row of `event_list`: what the phone keeps for the Needs you rule. */
@Serializable
private data class EventListDto(
    @SerialName("event_id") val eventId: String,
    @SerialName("created_by") val createdBy: String? = null,
    val who: String,
    @SerialName("starts_at") val startsAt: String,
    @SerialName("my_response") val myResponse: String? = null,
) {
    fun toState() =
        EventAnswerState(
            eventId = eventId,
            createdBy = createdBy,
            who = Attendees.fromKey(who),
            startsAt = parseInstant(startsAt),
            myResponse = EventAnswer.fromKey(myResponse),
        )
}

/** `next_together`: the next event flagged "We'll be together". */
@Serializable
private data class NextTogetherDto(
    @SerialName("event_id") val eventId: String,
    val title: String,
    val kind: String,
    @SerialName("all_day") val allDay: Boolean,
    @SerialName("starts_at") val startsAt: String,
    @SerialName("ends_at") val endsAt: String? = null,
) {
    fun toModel() =
        NextTogether(
            eventId = eventId,
            title = title,
            kind = EventKind.fromKey(kind),
            allDay = allDay,
            startsAt = parseInstant(startsAt),
            endsAt = endsAt?.let(::parseInstant),
        )
}
