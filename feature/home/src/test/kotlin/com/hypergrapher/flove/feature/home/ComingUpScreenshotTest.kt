package com.hypergrapher.flove.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.calendar.Attendees
import com.hypergrapher.flove.core.model.calendar.CalendarEvent
import com.hypergrapher.flove.core.model.calendar.ComingUpBoard
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.EventOccurrence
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
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Home's "Coming up" (M13 follow-up, D-208): full, with a birthday, and with nothing planned. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ComingUpScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 12, 22)

    private fun at(
        day: LocalDate,
        hour: Int,
    ) = day.atTime(LocalTime.of(hour, 0)).atZone(zone).toInstant()

    private fun occurrence(
        id: String,
        title: String,
        days: Long,
        kind: EventKind = EventKind.Plan,
        who: Attendees = Attendees.Both,
        allDay: Boolean = false,
        personId: String? = null,
    ): EventOccurrence {
        val auto = kind == EventKind.Birthday || kind == EventKind.Anniversary
        val event =
            CalendarEvent(
                id = id,
                title = title,
                notes = null,
                kind = kind,
                allDay = allDay || auto,
                together = who == Attendees.Both && !auto,
                recurrence = Recurrence.None,
                who = who,
                reminders = emptyList(),
                auto = auto,
                personId = personId,
                createdBy = if (auto) null else "partner",
                hidden = false,
                myResponse = null,
                partnerResponse = null,
            )
        val day = today.plusDays(days)
        return EventOccurrence(event, day, at(day, if (event.allDay) 0 else 19), null)
    }

    private val main =
        NextTogether("dinner", "Dinner at the harbour", EventKind.Date, false, at(today.plusDays(3), 19))

    private val events =
        listOf(
            occurrence("dentist", "Dentist", 1, who = Attendees.Me),
            occurrence("trip", "Weekend in Hamburg", 12, EventKind.Trip, allDay = true),
            occurrence("run", "Morning run with the new running club", 40, who = Attendees.Partner),
        )

    private fun state(board: ComingUpBoard) =
        ComingUpUiState(
            loaded = true,
            board = board,
            countdown = board.main?.let { TogetherCountdown.Days(3) },
            today = today,
            zone = zone,
            myId = "me",
        )

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        board: ComingUpBoard,
        book: SongBook = SongBook(),
    ) = rule.captureScreen(name, device, locale, settleMillis = SETTLE_MILLIS) {
        CompositionLocalProvider(LocalSongBook provides book) {
            Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg).padding(FloveTheme.spacing.screen)) {
                ComingUpSection(state(board), "Deniz", ComingUpActions())
            }
        }
    }

    @Test fun full_modern_en() = shoot("Home_ComingUp", FloveDevice.Modern, FloveLocale.En, ComingUpBoard(main, events))

    @Test fun full_small_de() = shoot("Home_ComingUp", FloveDevice.Small, FloveLocale.De, ComingUpBoard(main, events))

    @Test fun birthday_modern_en() =
        shoot(
            "Home_ComingUp_Birthday",
            FloveDevice.Modern,
            FloveLocale.En,
            ComingUpBoard(
                main,
                events.take(2),
                listOf(
                    occurrence("bd", "Deniz", 24, EventKind.Birthday, personId = "partner"),
                    occurrence("an", "Anniversary", 65, EventKind.Anniversary),
                ),
            ),
        )

    // M21C: our song stands on the anniversary
    private val sunday = testSong("sunday", "Second Sunday", "Northlight")

    private fun ourSong(
        device: FloveDevice,
        locale: FloveLocale,
    ) = shoot(
        "Home_ComingUp_OurSong",
        device,
        locale,
        ComingUpBoard(null, events.take(1), listOf(occurrence("an", "Anniversary", 0, EventKind.Anniversary))),
        SongBook(mapOf(sunday.id to sunday), sunday.id),
    )

    @Test fun ourSong_modern_en() = ourSong(FloveDevice.Modern, FloveLocale.En)

    @Test fun ourSong_small_de() = ourSong(FloveDevice.Small, FloveLocale.De)

    @Test fun empty_small_de() = shoot("Home_ComingUp_Empty", FloveDevice.Small, FloveLocale.De, ComingUpBoard())

    private companion object {
        const val SETTLE_MILLIS = 1500L
    }
}
