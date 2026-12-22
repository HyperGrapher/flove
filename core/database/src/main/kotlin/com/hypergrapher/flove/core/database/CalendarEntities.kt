package com.hypergrapher.flove.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.hypergrapher.flove.core.model.calendar.Attendees
import com.hypergrapher.flove.core.model.calendar.EventAnswer
import com.hypergrapher.flove.core.model.calendar.EventAnswerState

/**
 * M13: what the phone keeps of each event for the feed's Needs you rule (`event_list`, docs/design/02-backend.md 4.9).
 * The calendar's month and day lists are read from the server for the month shown, not from here.
 */
@Entity(tableName = "calendar_events")
data class CalendarEventEntity(
    @PrimaryKey val eventId: String,
    /** The creator, or null for an automatic event. */
    val createdBy: String?,
    /** Who is in it, seen by the creator (`me`, `partner` or `both`). */
    val who: String,
    /** Epoch microseconds, like the rest of the cache. */
    val startsAt: Long,
    /** My answer (`yes`, `maybe` or `no`), or null. */
    val myResponse: String?,
)

fun EventAnswerState.toEntity() =
    CalendarEventEntity(
        eventId = eventId,
        createdBy = createdBy,
        who = who.key,
        startsAt = startsAt.toEpochMicros(),
        myResponse = myResponse?.key,
    )

fun CalendarEventEntity.toModel() =
    EventAnswerState(
        eventId = eventId,
        createdBy = createdBy,
        who = Attendees.fromKey(who),
        startsAt = instantOfEpochMicros(startsAt),
        myResponse = EventAnswer.fromKey(myResponse),
    )
