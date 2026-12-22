package com.hypergrapher.flove.core.model.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** M13 follow-up, D-208: what Home's "Coming up" picks. */
class ComingUpBoardTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 22)
    private val now = Instant.parse("2026-12-22T12:00:00Z")

    private fun occurrence(
        id: String,
        days: Long,
        auto: Boolean = false,
        hidden: Boolean = false,
        hour: Long = 18,
    ): EventOccurrence {
        val day = today.plusDays(days)
        val event =
            CalendarEvent(
                id = id,
                title = id,
                notes = null,
                kind = if (auto) EventKind.Birthday else EventKind.Plan,
                allDay = auto,
                together = false,
                recurrence = Recurrence.None,
                who = Attendees.Both,
                reminders = emptyList(),
                auto = auto,
                personId = null,
                createdBy = if (auto) null else "me",
                hidden = hidden,
                myResponse = null,
                partnerResponse = null,
            )
        val start = day.atStartOfDay(zone).toInstant().plusSeconds(if (auto) 0 else hour * 3600)
        return EventOccurrence(event, day, start, null)
    }

    private fun together(occurrence: EventOccurrence) =
        NextTogether(occurrence.event.id, "t", EventKind.Date, false, occurrence.startsAt)

    private fun ids(list: List<EventOccurrence>) = list.map { it.event.id }

    @Test
    fun theMainEventIsNotRepeatedAndThreeFollowInOrder() {
        val dinner = occurrence("dinner", 2)
        val all = listOf(occurrence("d", 9), occurrence("b", 1), dinner, occurrence("c", 5), occurrence("a", 0))
        val board = comingUpBoard(together(dinner), all, now, zone)
        assertEquals("dinner", board.main?.eventId)
        assertEquals(listOf("a", "b", "c"), ids(board.events))
    }

    @Test
    fun aLaterDayOfTheMainEventIsStillListed() {
        val first = occurrence("weekly", 1)
        val board = comingUpBoard(together(first), listOf(first, occurrence("weekly", 8)), now, zone)
        assertEquals(listOf(today.plusDays(8)), board.events.map { it.day })
    }

    @Test
    fun occasionsWithinThreeMonthsAreShownOnceAndNotAsPlainRows() {
        val all =
            listOf(
                occurrence("near", 91, auto = true),
                occurrence("edge", 92, auto = true),
                occurrence("far", 93, auto = true),
                occurrence("near", 456, auto = true),
                occurrence("plan", 3),
            )
        val board = comingUpBoard(null, all, now, zone)
        assertEquals(listOf("near", "edge"), ids(board.occasions))
        assertEquals(listOf("plan"), ids(board.events))
    }

    @Test
    fun whatIsOverOrHiddenIsLeftOut() {
        // it is 12:00; neither has an end unless given one (D-209)
        val over = occurrence("over", 0, hour = 11)
        val running = occurrence("running", 0, hour = 11).let { it.copy(endsAt = now.plusSeconds(600)) }
        val all =
            listOf(over, running, occurrence("hidden", 1, hidden = true), occurrence("yesterday", -1, auto = true))
        val board = comingUpBoard(together(over), all, now, zone)
        assertNull(board.main)
        assertEquals(listOf("running"), ids(board.events))
        assertTrue(board.occasions.isEmpty())
    }

    @Test
    fun nothingAheadIsEmpty() {
        assertTrue(comingUpBoard(null, emptyList(), now, zone).isEmpty)
    }
}
