package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.database.FeedEventEntity
import com.hypergrapher.flove.core.database.toEpochMicros
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.calendar.Attendees
import com.hypergrapher.flove.core.model.calendar.CalendarEvent
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.EventSnapshot
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.calendar.Recurrence
import com.hypergrapher.flove.core.model.rituals.Feeling
import com.hypergrapher.flove.core.model.rituals.FeelingsState
import com.hypergrapher.flove.core.model.widget.WidgetFacts
import com.hypergrapher.flove.core.testing.FixedClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Duration

/** M18: what the widgets read. It has to work in a process that a push or the launcher has just started. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class WidgetDataRepositoryTest {
    private val now = FixedClock.instant
    private val tired = Feeling("tired", now, now.plus(Duration.ofHours(4)))
    private val dinner =
        NextTogether("e1", "Dinner", EventKind.Date, false, now.plus(Duration.ofDays(3)), now.plus(Duration.ofDays(4)))

    private fun dinnerEvent() =
        EventSnapshot(
            CalendarEvent(
                id = dinner.eventId,
                title = dinner.title,
                notes = null,
                kind = dinner.kind,
                allDay = false,
                together = true,
                recurrence = Recurrence.None,
                who = Attendees.Both,
                reminders = emptyList(),
                auto = false,
                personId = null,
                createdBy = ME.id,
                hidden = false,
                myResponse = null,
                partnerResponse = null,
            ),
            dinner.startsAt,
            dinner.endsAt,
        )

    private fun DataTestEnv.withEverything() =
        apply {
            coupleSource.snapshot = COUPLE
            ritualsSource.feelingsNow = FeelingsState(partner = tired)
            calendarSource.now = now
            calendarSource.seed(dinnerEvent())
        }

    @Test
    fun `a refresh stores what the widgets show`() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope).withEverything()
            assertEquals(WidgetRefresh.Done, env.widgetData.refresh())
            env.db.feedEventDao().upsertAll(listOf(nudge("n1", PARTNER.id), nudge("n2", ME.id)))
            env.profiles.refreshMe()
            val facts = env.widgetData.facts.first()
            assertEquals("Ada", facts.me?.displayName)
            assertEquals("Deniz", facts.partner?.displayName)
            assertEquals(tired, facts.feeling)
            assertEquals(dinner, facts.next)
            assertEquals(now, facts.nudgedAt)
            assertEquals(4, facts.questions?.items?.size)
        }

    // review M18 L5 and M2
    @Test
    fun `a refresh that could not reach the couple says so`() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope).withEverything()
            env.coupleSource.error = IOException()
            assertEquals(WidgetRefresh.Failed, env.widgetData.refresh())
        }

    @Test
    fun `a session that is never read is a failed refresh, not signed out`() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope, startState = SessionState.Unknown)
            assertEquals(WidgetRefresh.Failed, env.widgetData.refresh())
        }

    @Test
    fun `the facts are there before the session is`() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope).withEverything()
            env.widgetData.refresh()
            env.auth.state.value = SessionState.Unknown
            assertEquals(
                tired,
                env.widgetData.facts
                    .first()
                    .feeling,
            )
        }

    @Test
    fun `a feeling that ends and a date that is gone leave the phone`() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope).withEverything()
            env.widgetData.refresh()
            env.ritualsSource.feelingsNow = FeelingsState()
            env.calendarSource.events.clear()
            env.widgetData.refresh()
            val facts = env.widgetData.facts.first()
            assertNull(facts.feeling)
            assertNull(facts.next)
        }

    @Test
    fun `signing out empties the widgets`() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope).withEverything()
            env.widgetData.refresh()
            env.session.signOut()
            assertEquals(WidgetFacts(), env.widgetData.facts.first())
            env.auth.state.value = SessionState.SignedOut
            assertEquals(WidgetRefresh.SignedOut, env.widgetData.refresh())
        }

    @Test
    fun `the end of the couple takes the feeling and the date along`() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope).withEverything()
            env.widgetData.refresh()
            env.coupleSource.snapshot = null
            assertEquals(WidgetRefresh.Done, env.widgetData.refresh())
            assertNull(
                env.widgetData.facts
                    .first()
                    .couple,
            )
            assertNull(
                env.db
                    .widgetDao()
                    .observeFeeling(ME.id)
                    .first(),
            )
            assertNull(
                env.db
                    .widgetDao()
                    .observeNext(ME.id)
                    .first(),
            )
        }

    @Test
    fun `a job waits for the stored session`() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope, startState = SessionState.Unknown)
            var user: String? = null
            val waiting = launch { user = env.session.awaitSignedIn()?.userId }
            assertNull(user)
            env.auth.state.value = SessionState.SignedIn(ME.id)
            waiting.join()
            assertEquals(ME.id, user)
        }

    private fun nudge(
        id: String,
        from: String,
    ) = FeedEventEntity(
        id,
        "couple1",
        from,
        "nudge_sent",
        null,
        null,
        "2026-12-16",
        "{}",
        false,
        now.plusSeconds(if (from == ME.id) 60 else 0).toEpochMicros(),
    )
}
