package com.hypergrapher.flove.feature.feed

import com.hypergrapher.flove.core.data.FeedFiltersRepository
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.feed.FeedChip
import com.hypergrapher.flove.core.model.feed.FeedTypes
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate

/** The feed's view model on fakes and an in-memory Room (review M08 L3: the tests that were deferred). */
@RunWith(RobolectricTestRunner::class)
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class FeedViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context =
        androidx.test.core.app.ApplicationProvider
            .getApplicationContext<android.content.Context>()

    // the clock of the feature tests is 2026-12-16 18:00 in Berlin
    private val today = LocalDate.of(2026, 12, 16)

    private fun event(
        id: String,
        type: String = FeedTypes.QUESTION_ANSWERED,
        actor: String? = "partner",
        subject: String? = "item1",
        silent: Boolean = false,
        at: Long = 1_000,
    ) = FeedEvent(
        id,
        "couple1",
        actor,
        type,
        subject?.let { "question" },
        subject,
        today,
        """{"set_id":"set1","question_key":"key1"}""",
        silent,
        Instant.ofEpochSecond(at),
    )

    private suspend fun TestScope.env(events: List<FeedEvent>): FeatureEnv {
        val env = FeatureEnv(context, backgroundScope)
        env.coupleSource.snapshot = TEST_COUPLE
        env.profiles.refreshMe()
        env.couples.refresh()
        env.questions.refreshToday()
        env.feedSource.events = events
        return env
    }

    private fun vm(env: FeatureEnv) =
        FeedViewModel(env.feed, env.profiles, env.clock, FeedFiltersRepository(env.preferences))

    @Test
    fun showsTheFeedAndTheNeedsYouCount() =
        runTest(main.dispatcher) {
            val env = env(listOf(event("a1")))
            val state = vm(env).state.first { it.loaded && it.sections.isNotEmpty() && it.needsYouCount == 1 }
            assertEquals(1, state.needsYouCount)
            assertEquals(1, state.unreadCount)
            assertEquals("Deniz", state.partnerName)
            assertEquals(today, state.today)
            env.close()
        }

    // H1: the daily "new day" event is silent
    @Test
    fun aSilentNewDayEventIsNotARowAndNotUnread() =
        runTest(main.dispatcher) {
            val env = env(listOf(event("n1", FeedTypes.NEW_DAY, actor = null, subject = null, silent = true)))
            val vm = vm(env)
            val state = vm.state.first { it.loaded }
            assertTrue(state.sections.isEmpty())
            assertEquals(0, state.unreadCount)
            assertFalse(state.hasEvents)
            env.close()
        }

    // M7: my own events do not count as "there is something to filter"
    @Test
    fun onlyMyOwnEventsStillShowTheFirstRunEmptyState() =
        runTest(main.dispatcher) {
            val env = env(listOf(event("mine", actor = "me")))
            val state = vm(env).state.first { it.loaded }
            assertTrue(state.sections.isEmpty())
            assertFalse(state.hasEvents)
            env.close()
        }

    @Test
    fun openingARowMarksItReadAndTheServerIsTold() =
        runTest(main.dispatcher) {
            val env = env(listOf(event("a1")))
            val vm = vm(env)
            val row =
                vm.state
                    .first { it.sections.isNotEmpty() }
                    .sections
                    .first()
                    .rows
                    .first()
            vm.open(row)
            assertEquals(0, vm.state.first { it.unreadCount == 0 && it.loaded }.unreadCount)
            awaitReal("server told") { env.feedSource.markedRead.isNotEmpty() }
            assertEquals(listOf("a1"), env.feedSource.markedRead)
            env.close()
        }

    @Test
    fun theNeedsYouChipListsOnlyRowsThatWaitForMe() =
        runTest(main.dispatcher) {
            val env = env(listOf(event("a1"), event("p", FeedTypes.PAIRED, actor = null, subject = null, at = 2_000)))
            val vm = vm(env)
            vm.selectChip(FeedChip.NeedsYou)
            val state = vm.state.first { it.filters.chip == FeedChip.NeedsYou && it.sections.isNotEmpty() }
            assertEquals(
                listOf("a1"),
                state.sections
                    .single()
                    .rows
                    .map { it.first.event.id },
            )
            env.close()
        }

    // L7: "Mark all read" can be undone until the server is told
    @Test
    fun markAllReadMarksHereAtOnceAndTellsTheServerAfterTheUndoWindow() =
        runTest(main.dispatcher) {
            val env = env(listOf(event("a1")))
            val vm = vm(env)
            vm.state.first { it.unreadCount == 1 }
            vm.markAllRead()
            // the test scheduler skips the six seconds as soon as the test waits, so only the end result is checked;
            // the undo itself is covered by FeedRepositoryTest (the local marks and their removal)
            assertEquals(0, vm.state.first { it.unreadCount == 0 }.unreadCount)
            awaitReal("committed") { env.feedSource.markedAllRead == 1 }
            env.close()
        }

    /**
     * Room answers on its own threads and the ViewModel scope runs on the test scheduler: run the scheduler and wait
     * in real time (up to five seconds) for the state a step leads to.
     */
    private suspend fun awaitReal(
        what: String,
        condition: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "not reached in time: $what" }
            main.dispatcher.scheduler.runCurrent()
            withContext(Dispatchers.Default) { delay(10) }
        }
    }

    // review M09 M4: the text is on the row, and "Heart it" shows Hearted at once and tells the server
    @Test
    fun anAppreciationShowsItsTextAndCanBeHearted() =
        runTest(main.dispatcher) {
            val appreciation =
                FeedEvent(
                    "ap1",
                    "couple1",
                    "partner",
                    FeedTypes.APPRECIATION_SENT,
                    "appreciation",
                    "appr1",
                    today,
                    """{"body":"You made my day"}""",
                    false,
                    Instant.ofEpochSecond(2_000),
                )
            val env = env(listOf(appreciation))
            val vm = vm(env)
            backgroundScope.launch { vm.state.collect {} }
            val row =
                vm.state
                    .first { it.sections.isNotEmpty() }
                    .sections
                    .first()
                    .rows
                    .first()
            assertEquals("You made my day", row.first.body)
            assertFalse(row.first.hearted)
            vm.heart("appr1")
            assertTrue("appr1" in vm.state.first { "appr1" in it.heartedNow }.heartedNow)
            awaitReal("server told") { env.ritualsSource.hearted.isNotEmpty() }
            assertEquals(listOf("appr1"), env.ritualsSource.hearted)
            env.close()
        }
}
