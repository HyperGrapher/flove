package com.hypergrapher.flove.feature.calendar

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.calendar.Attendees
import com.hypergrapher.flove.core.model.calendar.EventAnswer
import com.hypergrapher.flove.core.model.calendar.EventSnapshot
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import com.hypergrapher.flove.core.testing.calendarEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration.Companion.seconds

/** Review M13 2026-12-22: the view models of the calendar, the editor and the detail. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelsTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val zone = ZoneId.of("Europe/Berlin")

    private suspend fun TestScope.paired(): FeatureEnv {
        val env = FeatureEnv(context, backgroundScope)
        env.coupleSource.snapshot = TEST_COUPLE
        env.couples.refresh()
        env.calendarSource.now = env.clock.now()
        return env
    }

    private fun FeatureEnv.seed(
        id: String,
        startsAt: Instant,
        together: Boolean = false,
        createdBy: String? = "me",
        length: Duration? = null,
    ) {
        val event = calendarEvent(id, title = id, createdBy = createdBy, together = together)
        calendarSource.seed(EventSnapshot(event, startsAt, length?.let { startsAt.plus(it) }))
    }

    private fun FeatureEnv.today(): LocalDate = clock.now().atZone(zone).toLocalDate()

    /**
     * How often events were read, once it has stopped changing. It waits on another thread: what a finished refresh
     * sets off is queued on this one, and a blocking wait would only let it run after the count.
     */
    private suspend fun TestScope.settledReads(env: FeatureEnv): Int {
        var reads = -1
        while (reads != env.calendarSource.ranges.size) {
            reads = env.calendarSource.ranges.size
            withContext(Dispatchers.IO) { Thread.sleep(SETTLE_MILLIS) }
            runCurrent()
        }
        return reads
    }

    private fun TestScope.calendarVm(env: FeatureEnv): CalendarViewModel {
        val vm = CalendarViewModel(env.calendar, env.couples, env.profiles, env.clock)
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun editor(
        env: FeatureEnv,
        handle: SavedStateHandle = SavedStateHandle(),
    ): EventEditorViewModel {
        val vm =
            EventEditorViewModel(
                null,
                null,
                false,
                null,
                null,
                handle,
                env.calendar,
                env.couples,
                env.profiles,
                env.clock,
            )
        vm.state.first { it.loaded }
        return vm
    }

    private fun EventEditorViewModel.form(): EditorForm = state.value.form!!

    @Test
    fun m6TappingDaysOfOneMonthDoesNotReadItAgain() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val vm = calendarVm(env)
            try {
                vm.state.first { it.loaded }
                // The refresh on opening reads the month once more when it lands. One of our own waits its turn behind
                // it, so nothing is still on its way when the counting starts, however slow the machine is.
                env.calendar.refresh()
                val calls = settledReads(env)
                val month = env.today().withDayOfMonth(1)
                vm.select(month.plusDays(2))
                vm.select(month.plusDays(3))
                vm.select(month.plusDays(4))
                vm.state.first { it.selected == month.plusDays(4) && it.loaded }
                assertEquals(calls, settledReads(env))
            } finally {
                env.close()
            }
        }

    @Test
    fun comingUpShowsTheNextThreeAfterTodayWhileTodayIsSelected() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val start = env.clock.now()
            listOf(0L, 1L, 2L, 40L, 50L).forEach { env.seed("in$it", start.plus(Duration.ofDays(it))) }
            val vm = calendarVm(env)
            try {
                val state = vm.state.first { it.comingUp.isNotEmpty() }
                assertEquals(listOf("in1", "in2", "in40"), state.comingUp.map { it.event.id })
                vm.select(env.today().plusDays(1))
                assertTrue(
                    vm.state
                        .first { it.selected != env.today() }
                        .comingUp
                        .isEmpty(),
                )
            } finally {
                env.close()
            }
        }

    @Test
    fun h2TheCardMovesOnAfterTheFirstEventEnds() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val start = env.clock.now()
            env.seed("first", start.plus(Duration.ofHours(1)), together = true, length = Duration.ofHours(1))
            env.seed("second", start.plus(Duration.ofDays(3)), together = true)
            val vm = calendarVm(env)
            try {
                vm.state.first { it.next?.eventId == "first" }
                env.clock.current = start.plus(Duration.ofHours(3))
                env.calendarSource.now = env.clock.now()
                advanceTimeBy(31_000)
                assertEquals(
                    "second",
                    vm.state
                        .first { it.next?.eventId == "second" }
                        .next
                        ?.eventId,
                )
            } finally {
                env.close()
            }
        }

    @Test
    fun m5AFailedBirthdayKeepsThePromptAndSaysSo() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            env.profiles.refreshMe()
            val vm = calendarVm(env)
            try {
                vm.state.first { it.birthdayMissing }
                env.calendarSource.error = IllegalStateException("offline")
                vm.setBirthday(LocalDate.of(1994, 3, 14))
                val state = vm.state.first { it.birthdayFailed }
                assertTrue(state.birthdayMissing)
            } finally {
                env.close()
            }
        }

    @Test
    fun m2AnEditorTimeOnADaylightSavingDayIsTheWallClockTime() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val vm = editor(env)
            try {
                for ((day, utc) in listOf(
                    LocalDate.of(2027, 3, 28) to "2027-03-28T18:00:00Z",
                    LocalDate.of(2027, 10, 31) to "2027-10-31T19:00:00Z",
                )) {
                    val expected = Instant.parse(utc)
                    vm.setDay(day)
                    vm.setStartMinutes(20 * 60)
                    assertEquals(expected, vm.form().startsAt)
                    vm.setDay(day.minusDays(1))
                    vm.setDay(day)
                    assertEquals(expected, vm.form().startsAt)
                    vm.setEndEnabled(true)
                    vm.setEndMinutes(21 * 60)
                    assertEquals(expected.plusSeconds(3600), vm.form().endsAt)
                    vm.setEndEnabled(false)
                    vm.setAllDay(true)
                    vm.setAllDay(false)
                    assertEquals(expected.minusSeconds(3600), vm.form().startsAt)
                }
            } finally {
                env.close()
            }
        }

    @Test
    fun togetherIsBothAndWithoutItTheEventIsOnePersons() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val vm = editor(env)
            try {
                assertTrue(vm.form().together)
                assertEquals(Attendees.Both, vm.form().who)
                vm.setTogether(false)
                assertEquals(Attendees.Me, vm.form().who)
                vm.setWho(Attendees.Both)
                assertEquals(Attendees.Me, vm.form().who)
                vm.setWho(Attendees.Partner)
                vm.setTitle("Call")
                val saved = CompletableDeferred<Unit>()
                vm.save(onDone = { saved.complete(Unit) })
                saved.await()
                val sent =
                    env.calendarSource.events.values
                        .single()
                        .event
                assertFalse(sent.together)
                assertEquals(Attendees.Partner, sent.who)
                vm.setTogether(true)
                assertEquals(Attendees.Both, vm.form().who)
            } finally {
                env.close()
            }
        }

    @Test
    fun m1SwitchingAllDayDropsRemindersThatDoNotApply() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val vm = editor(env)
            try {
                vm.toggleReminder(10)
                vm.setAllDay(true)
                assertTrue(vm.form().reminders.isEmpty())
                vm.toggleReminder(900)
                vm.setAllDay(false)
                assertTrue(vm.form().reminders.isEmpty())
            } finally {
                env.close()
            }
        }

    @Test
    fun m4ARecreatedEditorHasTheTypedTitleAndBackAsks() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val handle = SavedStateHandle()
            val vm = editor(env, handle)
            try {
                var left = 0
                vm.onBack { left++ }
                assertEquals(1, left)
                vm.setTitle("Picnic")
                vm.onBack { left++ }
                assertEquals(1, left)
                assertTrue(vm.state.value.askDiscard)

                val again = editor(env, handle)
                assertEquals("Picnic", again.form().title)
                assertTrue(again.state.value.dirty)
                assertEquals(vm.form(), again.form())
            } finally {
                env.close()
            }
        }

    @Test
    fun m5AFailedAnswerIsKeptForTheScreenUntilTheNextOne() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            env.seed("dinner", env.clock.now().plus(Duration.ofDays(1)), createdBy = "partner")
            val vm = EventViewModel("dinner", null, env.calendar, env.couples, env.profiles)
            backgroundScope.launch { vm.state.collect {} }
            try {
                vm.state.first { it.loaded }
                env.calendarSource.error = IllegalStateException("offline")
                vm.respond(EventAnswer.Yes)
                assertNotNull(vm.state.first { it.actionFailed != null }.actionFailed)
                env.calendarSource.error = null
                vm.respond(EventAnswer.Yes)
                assertNull(vm.state.first { it.event?.event?.myResponse == EventAnswer.Yes }.actionFailed)
            } finally {
                env.close()
            }
        }

    private companion object {
        const val SETTLE_MILLIS = 300L
    }
}
