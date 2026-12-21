package com.hypergrapher.flove.core.model.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

class AttendanceTest {
    @Test
    fun aMeEventIsTheCreatorsAlone() {
        assertEquals(Attendance(me = true, partner = false), Attendees.Me.attendanceFor(creatorIsMe = true))
        assertEquals(Attendance(me = false, partner = true), Attendees.Me.attendanceFor(creatorIsMe = false))
    }

    @Test
    fun aPartnerEventIsTheOtherOneAlone() {
        assertEquals(Attendance(me = false, partner = true), Attendees.Partner.attendanceFor(creatorIsMe = true))
        assertEquals(Attendance(me = true, partner = false), Attendees.Partner.attendanceFor(creatorIsMe = false))
    }

    @Test
    fun aBothEventIsForBoth() {
        assertEquals(Attendance(me = true, partner = true), Attendees.Both.attendanceFor(creatorIsMe = true))
        assertEquals(Attendance(me = true, partner = true), Attendees.Both.attendanceFor(creatorIsMe = false))
    }

    @Test
    fun anUnknownAttendeeKeyIsBoth() {
        assertEquals(Attendees.Both, Attendees.fromKey("everyone"))
        assertEquals(Attendees.Partner, Attendees.fromKey("partner"))
    }
}

class TogetherCountdownTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val now = Instant.parse("2026-12-21T09:00:00Z")

    @Test
    fun fifteenMinutesAheadReadsMinutes() {
        assertEquals(
            TogetherCountdown.Minutes(15),
            TogetherCountdowns.of(now.plusSeconds(15 * 60), now, zone, allDay = false),
        )
    }

    @Test
    fun partOfAMinuteRoundsUp() {
        assertEquals(
            TogetherCountdown.Minutes(2),
            TogetherCountdowns.of(now.plusSeconds(90), now, zone, allDay = false),
        )
    }

    @Test
    fun twoAndAHalfHoursReadsHours() {
        assertEquals(
            TogetherCountdown.Hours(2),
            TogetherCountdowns.of(now.plusSeconds(150 * 60), now, zone, allDay = false),
        )
    }

    @Test
    fun aDayAndAHalfReadsDays() {
        assertEquals(
            TogetherCountdown.Days(1),
            TogetherCountdowns.of(now.plusSeconds(36 * 3600), now, zone, allDay = false),
        )
    }

    @Test
    fun aStartedEventIsToday() {
        assertEquals(TogetherCountdown.Today, TogetherCountdowns.of(now.minusSeconds(60), now, zone, allDay = false))
        assertEquals(TogetherCountdown.Today, TogetherCountdowns.of(now, now, zone, allDay = false))
    }

    @Test
    fun anAllDayEventOfTodayIsToday() {
        // Midnight of 21 December in Berlin is 23:00 UTC of the day before.
        val midnightToday = Instant.parse("2026-12-20T23:00:00Z")
        val later = Instant.parse("2026-12-21T12:00:00Z")
        assertEquals(TogetherCountdown.Today, TogetherCountdowns.of(midnightToday, later, zone, allDay = true))
    }

    @Test
    fun anAllDayEventOfTomorrowCountsHoursToMidnight() {
        // Midnight of 22 December in Berlin is 23:00 UTC; from 09:00 UTC that is fourteen hours.
        val midnightTomorrow = Instant.parse("2026-12-21T23:00:00Z")
        assertEquals(TogetherCountdown.Hours(14), TogetherCountdowns.of(midnightTomorrow, now, zone, allDay = true))
    }
}

class MonthGridTest {
    @Test
    fun englishWeeksStartOnSunday() {
        val rows = monthGrid(YearMonth.of(2026, 12), weekStartFor(Locale.US))
        assertEquals(
            listOf<LocalDate?>(
                null,
                null,
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 2),
                LocalDate.of(2026, 12, 3),
                LocalDate.of(2026, 12, 4),
                LocalDate.of(2026, 12, 5),
            ),
            rows[0],
        )
    }

    @Test
    fun germanWeeksStartOnMonday() {
        assertEquals(DayOfWeek.SUNDAY, weekStartFor(Locale.US))
        assertEquals(DayOfWeek.MONDAY, weekStartFor(Locale.GERMAN))
        assertEquals(DayOfWeek.MONDAY, weekStartFor(Locale.GERMANY))
        // 1 December 2026 is a Tuesday, so the German first week starts with one blank (Monday 30 November).
        val rows = monthGrid(YearMonth.of(2026, 12), DayOfWeek.MONDAY)
        assertEquals(
            listOf<LocalDate?>(
                null,
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 2),
                LocalDate.of(2026, 12, 3),
                LocalDate.of(2026, 12, 4),
                LocalDate.of(2026, 12, 5),
                LocalDate.of(2026, 12, 6),
            ),
            rows[0],
        )
    }

    @Test
    fun aMonthHasItsDaysAndFullRows() {
        val rows = monthGrid(YearMonth.of(2026, 12), DayOfWeek.MONDAY)
        val days = rows.flatten().filterNotNull()
        assertEquals(31, days.size)
        assertTrue(rows.all { it.size == 7 })
        assertEquals(LocalDate.of(2026, 12, 31), rows.last()[3])
        assertEquals(5, rows.size)
    }

    @Test
    fun aMonthThatStartsOnTheWeekStartHasNoLeadingBlanks() {
        // 1 March 2027 is a Monday.
        val rows = monthGrid(YearMonth.of(2027, 3), DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2027, 3, 1), rows[0][0])
    }
}

class EventTimesTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    @Test
    fun theCouplesZoneDecidesTheClock() {
        // 18:00 UTC is 20:00 in Berlin in summer time, and 21:00 in Istanbul.
        val instant = Instant.parse("2027-06-10T18:00:00Z")
        assertEquals("20:00", EventTimes.clock(instant, berlin, twentyFourHour = true, locale = Locale.GERMANY))
        assertEquals(
            "21:00",
            EventTimes.clock(instant, ZoneId.of("Europe/Istanbul"), twentyFourHour = true, locale = Locale.GERMANY),
        )
    }

    @Test
    fun twelveHourClockReadsAmPm() {
        val instant = Instant.parse("2027-06-10T18:00:00Z")
        assertEquals("8:00 PM", EventTimes.clock(instant, berlin, twentyFourHour = false, locale = Locale.US))
    }

    @Test
    fun aDefaultStartIsTheNextFullHourInTheZone() {
        val now = Instant.parse("2026-12-21T09:37:12Z")
        // 10:37 in Berlin: the next full hour is 11:00 Berlin time, which is 10:00 UTC.
        assertEquals(Instant.parse("2026-12-21T10:00:00Z"), defaultStart(now, berlin))
    }
}

class EventDraftTest {
    private val start = Instant.parse("2027-02-01T18:00:00Z")

    private fun draft(
        title: String = "Dinner",
        notes: String = "",
        allDay: Boolean = false,
        endsAt: Instant? = null,
        reminders: List<Int> = emptyList(),
    ) = EventDraft(
        title = title,
        notes = notes,
        allDay = allDay,
        startsAt = start,
        endsAt = endsAt,
        kind = EventKind.Date,
        together = true,
        recurrence = Recurrence.None,
        who = Attendees.Both,
        reminders = reminders,
    )

    @Test
    fun aGoodDraftHasNoProblems() {
        assertTrue(draft().problems().isEmpty())
    }

    @Test
    fun aBlankTitleIsMissing() {
        assertEquals(setOf(DraftProblem.TitleMissing), draft(title = "   ").problems())
    }

    @Test
    fun aLongTitleIsTooLong() {
        assertEquals(setOf(DraftProblem.TitleTooLong), draft(title = "t".repeat(81)).problems())
        assertTrue(draft(title = "t".repeat(80)).problems().isEmpty())
    }

    @Test
    fun longNotesAreRefused() {
        assertEquals(setOf(DraftProblem.NotesTooLong), draft(notes = "n".repeat(1001)).problems())
    }

    @Test
    fun anEndThatIsNotAfterTheStartIsRefused() {
        assertEquals(setOf(DraftProblem.EndNotAfterStart), draft(endsAt = start.minusSeconds(60)).problems())
        assertEquals(setOf(DraftProblem.EndNotAfterStart), draft(endsAt = start).problems())
        assertTrue(draft(endsAt = start.plusSeconds(3600)).problems().isEmpty())
    }

    @Test
    fun anAllDayEventIgnoresTheEnd() {
        assertTrue(draft(allDay = true, endsAt = start.minusSeconds(60)).problems().isEmpty())
    }

    @Test
    fun reminderOffsetsAreTheEditorsChoices() {
        assertTrue(draft(reminders = listOf(0, 10, 1440)).problems().isEmpty())
        assertEquals(setOf(DraftProblem.Reminders), draft(reminders = listOf(5)).problems())
        assertEquals(setOf(DraftProblem.Reminders), draft(reminders = List(7) { 10 }).problems())
    }

    @Test
    fun titleAndNotesAreTrimmed() {
        assertEquals("Dinner", draft(title = "  Dinner ").cleanTitle)
        assertEquals(null, draft(notes = "  ").cleanNotes)
        assertEquals("Karaköy", draft(notes = " Karaköy ").cleanNotes)
    }
}

class CalendarRulesTest {
    private val now = Instant.parse("2027-02-01T12:00:00Z")
    private val me = "ada"

    private fun state(
        id: String,
        createdBy: String? = "ben",
        who: Attendees = Attendees.Both,
        startsAt: Instant = now.plusSeconds(3600),
        myResponse: EventAnswer? = null,
    ) = EventAnswerState(id, createdBy, who, startsAt, myResponse)

    @Test
    fun aPartnersEventWithoutMyAnswerIsAwaiting() {
        val result = CalendarRules.awaitingMyAnswer(listOf(state("dinner")), me, now)
        assertEquals(setOf("dinner"), result)
    }

    @Test
    fun answeredEventsAreNotAwaiting() {
        val result = CalendarRules.awaitingMyAnswer(listOf(state("dinner", myResponse = EventAnswer.Maybe)), me, now)
        assertTrue(result.isEmpty())
    }

    @Test
    fun myOwnEventsAreNeverAwaiting() {
        assertTrue(CalendarRules.awaitingMyAnswer(listOf(state("mine", createdBy = me)), me, now).isEmpty())
    }

    @Test
    fun anEventThatIsNotForMeIsNotAwaiting() {
        // the partner's "me" event is the partner's alone
        assertTrue(CalendarRules.awaitingMyAnswer(listOf(state("alone", who = Attendees.Me)), me, now).isEmpty())
    }

    @Test
    fun aStartMoreThanADayAgoIsNotAwaiting() {
        val old = state("old", startsAt = now.minusSeconds(2 * 24 * 3600))
        val yesterday = state("yesterday", startsAt = now.minusSeconds(20 * 3600))
        assertEquals(setOf("yesterday"), CalendarRules.awaitingMyAnswer(listOf(old, yesterday), me, now))
    }

    @Test
    fun automaticEventsAreNeverAwaiting() {
        assertTrue(CalendarRules.awaitingMyAnswer(listOf(state("birthday", createdBy = null)), me, now).isEmpty())
    }

    @Test
    fun askedToAnswerNeedsAnAttendingCreatorOtherThanMe() {
        val event =
            CalendarEvent(
                id = "e",
                title = "t",
                notes = null,
                kind = EventKind.Plan,
                allDay = false,
                together = false,
                recurrence = Recurrence.None,
                who = Attendees.Both,
                reminders = emptyList(),
                auto = false,
                personId = null,
                createdBy = "ben",
                hidden = false,
                myResponse = null,
                partnerResponse = null,
            )
        assertTrue(event.asksMeToAnswer(me))
        assertFalse(event.copy(createdBy = me).asksMeToAnswer(me))
        assertFalse(event.copy(createdBy = null).asksMeToAnswer(me))
    }
}
