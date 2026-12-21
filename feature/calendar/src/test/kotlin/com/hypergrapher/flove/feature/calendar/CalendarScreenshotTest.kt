package com.hypergrapher.flove.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.calendar.Attendees
import com.hypergrapher.flove.core.model.calendar.CalendarEvent
import com.hypergrapher.flove.core.model.calendar.EventAnswer
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.EventOccurrence
import com.hypergrapher.flove.core.model.calendar.EventSnapshot
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.calendar.Recurrence
import com.hypergrapher.flove.core.model.calendar.TogetherCountdown
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * The calendar screens on the two reference phones (docs/design/10-testing.md): the month, the editor and the detail.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CalendarScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) = rule.captureScreen(name, device, locale, settleMillis = SETTLE_MILLIS) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { content() }
    }

    @Test fun month_modern_en() =
        shoot("Calendar_Month", FloveDevice.Modern, FloveLocale.En) {
            CalendarContent(calendarState(TODAY, monthDays()), US_CLOCK, noCalendarActions())
        }

    @Test fun month_small_de() =
        shoot("Calendar_Month", FloveDevice.Small, FloveLocale.De) {
            CalendarContent(calendarState(TODAY, monthDays()), GERMAN_CLOCK, noCalendarActions())
        }

    @Test fun emptyDay_small_en() =
        shoot("Calendar_EmptyDay", FloveDevice.Small, FloveLocale.En) {
            CalendarContent(calendarState(LocalDate.of(2026, 12, 24), monthDays()), US_CLOCK, noCalendarActions())
        }

    @Test fun birthdayPrompt_modern_en() =
        shoot("Calendar_BirthdayPrompt", FloveDevice.Modern, FloveLocale.En) {
            CalendarContent(calendarState(TODAY, monthDays(), birthdayMissing = true), US_CLOCK, noCalendarActions())
        }

    @Test fun editorAllDay_modern_en() =
        shoot("Editor_AllDay", FloveDevice.Modern, FloveLocale.En) {
            EventEditorContent(
                state = editorState(allDayForm()),
                clock = US_CLOCK,
                actions = noEditorActions(),
            )
        }

    @Test fun editorTimed_small_de() =
        shoot("Editor_Timed", FloveDevice.Small, FloveLocale.De) {
            EventEditorContent(
                state = editorState(timedForm()),
                clock = GERMAN_CLOCK,
                actions = noEditorActions(),
            )
        }

    @Test fun detailAsked_modern_en() =
        shoot("Event_AskedToAnswer", FloveDevice.Modern, FloveLocale.En) {
            EventContent(
                state = detailState(partnerPlanned()),
                clock = US_CLOCK,
                actions = noEventActions(),
            )
        }

    @Test fun detailCreated_small_de() =
        shoot("Event_CreatedByMe", FloveDevice.Small, FloveLocale.De) {
            EventContent(
                state = detailState(myPlanned()),
                clock = GERMAN_CLOCK,
                actions = noEventActions(),
            )
        }

    private companion object {
        const val SETTLE_MILLIS = 1500L
        const val ME = "me"
        const val PARTNER = "partner"
        val ZONE: ZoneId = ZoneId.of("Europe/Berlin")
        val TODAY: LocalDate = LocalDate.of(2026, 12, 19)
        val US_CLOCK = ClockStyle(Locale.US, twentyFourHour = false)
        val GERMAN_CLOCK = ClockStyle(Locale.GERMANY, twentyFourHour = true)

        fun at(
            day: LocalDate,
            hour: Int,
            minute: Int = 0,
        ): Instant = day.atTime(hour, minute).atZone(ZONE).toInstant()

        fun event(
            id: String,
            title: String,
            kind: EventKind,
            allDay: Boolean = false,
            together: Boolean = false,
            who: Attendees = Attendees.Both,
            recurrence: Recurrence = Recurrence.None,
            reminders: List<Int> = emptyList(),
            auto: Boolean = false,
            createdBy: String? = ME,
            myResponse: EventAnswer? = null,
            partnerResponse: EventAnswer? = null,
        ) = CalendarEvent(
            id = id,
            title = title,
            notes = null,
            kind = kind,
            allDay = allDay,
            together = together,
            recurrence = recurrence,
            who = who,
            reminders = reminders,
            auto = auto,
            personId = null,
            createdBy = createdBy,
            hidden = false,
            myResponse = myResponse,
            partnerResponse = partnerResponse,
        )

        /** December 2026 as the couple sees it: a birthday, the anniversary, a dinner (together), a trip. */
        fun monthDays(): Map<LocalDate, List<EventOccurrence>> {
            val birthday = event("b", "Deniz", EventKind.Birthday, allDay = true, auto = true, createdBy = null)
            val anniversary = event("a", "", EventKind.Anniversary, allDay = true, auto = true, createdBy = null)
            val dinner =
                event(
                    "d",
                    "Dinner",
                    EventKind.Date,
                    together = true,
                    reminders = listOf(10),
                    myResponse = EventAnswer.Yes,
                )
            val plan = event("p", "Film night", EventKind.Plan, who = Attendees.Partner)
            val trip = event("t", "Lake weekend", EventKind.Trip, allDay = true)
            val dinnerDay = TODAY
            return listOf(
                EventOccurrence(birthday, LocalDate.of(2026, 12, 5), at(LocalDate.of(2026, 12, 5), 0), null),
                EventOccurrence(anniversary, LocalDate.of(2026, 12, 12), at(LocalDate.of(2026, 12, 12), 0), null),
                EventOccurrence(dinner, dinnerDay, at(dinnerDay, 19), at(dinnerDay, 21, 30)),
                EventOccurrence(plan, dinnerDay, at(dinnerDay, 21), null),
                EventOccurrence(trip, LocalDate.of(2026, 12, 28), at(LocalDate.of(2026, 12, 28), 0), null),
            ).groupBy { it.day }
        }

        fun calendarState(
            selected: LocalDate,
            days: Map<LocalDate, List<EventOccurrence>>,
            birthdayMissing: Boolean = false,
        ) = CalendarUiState(
            loaded = true,
            zone = ZONE,
            today = TODAY,
            selected = selected,
            days = days,
            next =
                NextTogether(
                    eventId = "d",
                    title = "Dinner",
                    kind = EventKind.Date,
                    allDay = false,
                    startsAt = at(TODAY, 19),
                ),
            countdown = TogetherCountdown.Days(3),
            now = Instant.parse("2026-12-16T10:00:00Z"),
            birthdayMissing = birthdayMissing,
            myId = ME,
            myInitial = "A",
            partnerName = "Deniz",
            partnerInitial = "D",
        )

        fun allDayForm() =
            EditorForm(
                title = "Lake weekend",
                allDay = true,
                startsAt = at(LocalDate.of(2026, 12, 28), 0),
                kind = EventKind.Trip,
                who = Attendees.Both,
            )

        fun timedForm() =
            EditorForm(
                title = "Dinner",
                notes = "Pasta and the good wine",
                startsAt = at(TODAY, 19),
                endsAt = at(TODAY, 21, 30),
                kind = EventKind.Date,
                together = true,
                who = Attendees.Both,
                recurrence = Recurrence.Monthly,
                reminders = listOf(10, 60),
            )

        fun editorState(form: EditorForm) =
            EventEditorUiState(loaded = true, zone = ZONE, form = form, partnerName = "Deniz")

        fun partnerPlanned(): EventSnapshot {
            val e = event("e", "Dinner", EventKind.Date, together = true, reminders = listOf(10), createdBy = PARTNER)
            return EventSnapshot(e, at(TODAY, 19), at(TODAY, 21, 30))
        }

        fun myPlanned(): EventSnapshot {
            val e =
                event(
                    "e",
                    "Lake weekend",
                    EventKind.Trip,
                    allDay = true,
                    partnerResponse = EventAnswer.Yes,
                )
            return EventSnapshot(e, at(LocalDate.of(2026, 12, 28), 0), null)
        }

        fun detailState(snapshot: EventSnapshot) =
            EventUiState(
                loaded = true,
                event = snapshot,
                zone = ZONE,
                myId = ME,
                myInitial = "A",
                partnerName = "Deniz",
                partnerInitial = "D",
            )

        fun noCalendarActions() =
            CalendarActions(
                onBack = {},
                onAdd = {},
                onOpenEvent = {},
                onPreviousMonth = {},
                onNextMonth = {},
                onSelect = {},
                onSetBirthday = {},
                onRetry = {},
            )

        fun noEditorActions() =
            EditorActions(
                onBack = {},
                onTitle = {},
                onNotes = {},
                onAllDay = {},
                onDay = {},
                onStartMinutes = {},
                onEndEnabled = {},
                onEndDay = {},
                onEndMinutes = {},
                onKind = {},
                onTogether = {},
                onWho = {},
                onRecurrence = {},
                onReminder = {},
                onSave = {},
            )

        fun noEventActions() =
            EventActions(
                onBack = {},
                onEdit = {},
                onRespond = {},
                onDelete = {},
                onHide = {},
                onRetry = {},
            )
    }
}
