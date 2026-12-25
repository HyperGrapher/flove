package com.hypergrapher.flove.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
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
import com.hypergrapher.flove.core.testing.testSong
import com.hypergrapher.flove.core.ui.songs.LocalSongBook
import com.hypergrapher.flove.core.ui.songs.SongBook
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
        scrollToEnd: Boolean = false,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) = rule.captureScreen(name, device, locale, scrollToEnd = scrollToEnd, settleMillis = SETTLE_MILLIS) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { content() }
    }

    @Test fun month_modern_en() =
        shoot("Calendar_Month", FloveDevice.Modern, FloveLocale.En) {
            CalendarContent(calendarState(TODAY, monthDays()), US_CLOCK, noCalendarActions())
        }

    // review M19 L1
    @Test fun monthFailed_modern_en() =
        shoot("Calendar_Failed", FloveDevice.Modern, FloveLocale.En, scrollToEnd = true) {
            CalendarContent(
                CalendarUiState(failed = true, today = TODAY, selected = TODAY),
                US_CLOCK,
                noCalendarActions(),
            )
        }

    @Test fun monthFailed_small_de() =
        shoot("Calendar_Failed", FloveDevice.Small, FloveLocale.De, scrollToEnd = true) {
            CalendarContent(
                CalendarUiState(failed = true, today = TODAY, selected = TODAY),
                GERMAN_CLOCK,
                noCalendarActions(),
            )
        }

    @Test fun eventFailed_modern_en() =
        shoot("Event_Failed", FloveDevice.Modern, FloveLocale.En) {
            EventContent(EventUiState(loaded = true, failed = true), US_CLOCK, noEventActions())
        }

    @Test fun eventFailed_small_de() =
        shoot("Event_Failed", FloveDevice.Small, FloveLocale.De) {
            EventContent(EventUiState(loaded = true, failed = true), GERMAN_CLOCK, noEventActions())
        }

    @Test fun month_small_de() =
        shoot("Calendar_Month", FloveDevice.Small, FloveLocale.De) {
            CalendarContent(calendarState(TODAY, monthDays()), GERMAN_CLOCK, noCalendarActions())
        }

    // D-209: late in the evening, today's events are past and read dimmed
    @Test fun past_small_de() =
        shoot("Calendar_PastToday", FloveDevice.Small, FloveLocale.De, scrollToEnd = true) {
            val evening = Instant.parse("2026-12-19T22:00:00Z")
            CalendarContent(
                calendarState(TODAY, monthDays()).copy(now = evening),
                GERMAN_CLOCK,
                noCalendarActions(),
            )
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

    @Test fun comingUp_modern_en() =
        shoot("Calendar_ComingUp", FloveDevice.Modern, FloveLocale.En) {
            CalendarContent(comingUpState(), US_CLOCK, noCalendarActions())
        }

    @Test fun comingUp_small_de() =
        shoot("Calendar_ComingUp", FloveDevice.Small, FloveLocale.De) {
            CalendarContent(comingUpState(), GERMAN_CLOCK, noCalendarActions())
        }

    @Test fun comingUpEnd_small_de() =
        shoot("Calendar_ComingUp", FloveDevice.Small, FloveLocale.De, scrollToEnd = true) {
            CalendarContent(comingUpState(), GERMAN_CLOCK, noCalendarActions())
        }

    @Test fun editorTogether_modern_en() =
        shoot("Editor_Together", FloveDevice.Modern, FloveLocale.En) {
            EventEditorContent(editorState(timedForm().copy(notes = "")), US_CLOCK, noEditorActions())
        }

    @Test fun editorJustMe_small_de() =
        shoot("Editor_JustMe", FloveDevice.Small, FloveLocale.De) {
            EventEditorContent(
                editorState(allDayForm().copy(together = false, who = Attendees.Me, reminders = listOf(900))),
                GERMAN_CLOCK,
                noEditorActions(),
            )
        }

    @Test fun editorJustMeEnd_small_de() =
        shoot("Editor_JustMe", FloveDevice.Small, FloveLocale.De, scrollToEnd = true) {
            EventEditorContent(
                editorState(allDayForm().copy(together = false, who = Attendees.Me, reminders = listOf(900))),
                GERMAN_CLOCK,
                noEditorActions(),
            )
        }

    @Test fun detailBirthday_modern_en() =
        shoot("Event_Birthday", FloveDevice.Modern, FloveLocale.En) {
            EventContent(detailState(birthday(), LocalDate.of(2027, 3, 14)), US_CLOCK, noEventActions())
        }

    @Test fun detailAnniversary_modern_en() =
        shoot("Event_Anniversary", FloveDevice.Modern, FloveLocale.En) {
            val sunday = testSong("sunday", "Second Sunday", "Northlight")
            CompositionLocalProvider(LocalSongBook provides SongBook(mapOf(sunday.id to sunday), sunday.id)) {
                EventContent(detailState(anniversary(), LocalDate.of(2027, 2, 12)), US_CLOCK, noEventActions())
            }
        }

    @Test fun detailWeekly_small_de() =
        shoot("Event_Weekly", FloveDevice.Small, FloveLocale.De) {
            EventContent(detailState(weekly(), TODAY), GERMAN_CLOCK, noEventActions())
        }

    companion object {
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
            myName = "Ada",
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

        /** The month with nothing today but the next three events listed under it. */
        fun comingUpState(): CalendarUiState {
            val days = monthDays()
            val later =
                listOf(
                    EventOccurrence(
                        event("b", "Deniz", EventKind.Birthday, allDay = true, auto = true, createdBy = null),
                        LocalDate.of(2026, 12, 24),
                        at(LocalDate.of(2026, 12, 24), 0),
                        null,
                    ),
                    EventOccurrence(
                        event("n", "New Year's Eve at Ece's", EventKind.Plan, createdBy = PARTNER),
                        LocalDate.of(2026, 12, 31),
                        at(LocalDate.of(2026, 12, 31), 21),
                        null,
                    ),
                    EventOccurrence(
                        event("s", "Swimming", EventKind.Date, together = true, reminders = listOf(120)),
                        LocalDate.of(2027, 1, 2),
                        at(LocalDate.of(2027, 1, 2), 10),
                        null,
                    ),
                )
            return calendarState(LocalDate.of(2026, 12, 19), days - LocalDate.of(2026, 12, 19)).copy(comingUp = later)
        }

        fun birthday(): EventSnapshot {
            val e =
                event(
                    "b",
                    "Deniz",
                    EventKind.Birthday,
                    allDay = true,
                    recurrence = Recurrence.Yearly,
                    reminders = listOf(900),
                    auto = true,
                    createdBy = null,
                ).copy(personId = PARTNER)
            return EventSnapshot(e, at(LocalDate.of(1994, 3, 14), 0), null)
        }

        fun anniversary(): EventSnapshot =
            birthday().let {
                it.copy(
                    event =
                        it.event.copy(
                            id = "a",
                            title = "Anniversary",
                            kind = EventKind.Anniversary,
                            personId = null,
                        ),
                )
            }

        fun weekly(): EventSnapshot {
            val e =
                event(
                    "w",
                    "Walk by the river",
                    EventKind.Date,
                    together = true,
                    recurrence = Recurrence.Weekly,
                    reminders = listOf(60),
                )
            val start = LocalDate.of(2026, 10, 3)
            return EventSnapshot(e, at(start, 17), at(start, 18))
        }

        fun detailState(
            snapshot: EventSnapshot,
            day: LocalDate? = null,
        ) = EventUiState(
            loaded = true,
            event = snapshot,
            times = snapshot.shownTimes(day, ZONE),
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
                onOpenEvent = { _, _ -> },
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
