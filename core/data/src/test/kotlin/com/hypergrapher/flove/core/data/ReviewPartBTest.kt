package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.model.FeedEvent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/** Review 2026-12-17, part B: feed catch-up paging (M11) and one couple row per account (M8, M10). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ReviewPartBTest {
    private fun event(n: Int) =
        FeedEvent(
            "e%03d".format(n),
            "couple1",
            "partner",
            "question_answered",
            null,
            null,
            LocalDate.of(2026, 12, 16),
            "{}",
            false,
            Instant.ofEpochSecond(1_000L + n),
        )

    @Test
    fun aLongGapIsFilledPageByPageUntilTheCacheMeetsTheServer_M11() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            val size = com.hypergrapher.flove.core.network.FeedDataSource.FEED_PAGE_SIZE
            env.feedSource.events = (1..size).map(::event)
            env.feed.refreshLatest("couple1")
            // the phone slept: 2.5 pages of new events appeared on the server
            env.feedSource.events = (1..size + size * 5 / 2).map(::event)
            env.feedSource.fetchCalls = 0
            env.feed.refreshLatest("couple1")
            assertEquals(3, env.feedSource.fetchCalls)
            assertEquals(size + size * 5 / 2, env.db.feedEventDao().count("couple1"))
            env.close()
        }

    @Test
    fun anEmptyFeedOnlyNeedsTheFirstPage_M11() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            val size = com.hypergrapher.flove.core.network.FeedDataSource.FEED_PAGE_SIZE
            env.feedSource.events = (1..size * 3).map(::event)
            env.feed.refreshLatest("couple1")
            assertEquals(1, env.feedSource.fetchCalls)
            env.close()
        }

    @Test
    fun repairingLeavesExactlyOneCoupleRowAndNoOldFeed_M8() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            env.feedSource.events = listOf(event(1))
            env.feed.refreshLatest("couple1")
            assertEquals(1, env.db.feedEventDao().count("couple1"))

            val next = COUPLE.copy(couple = COUPLE.couple.copy(id = "couple2"), partnerId = "partner2")
            env.coupleSource.snapshot = next
            env.couples.refresh()
            assertEquals(
                1,
                env.db
                    .coupleDao()
                    .observeAll()
                    .first()
                    .size,
            )
            assertEquals(0, env.db.feedEventDao().count("couple1"))
            env.close()
        }
}
