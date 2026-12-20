package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.feed.FeedTypes
import com.hypergrapher.flove.core.testing.FakeStreakDataSource
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/** M10: the shared streak's state, and the heart burst that plays once per milestone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class StreakRepositoryTest {
    private fun milestone(
        id: String,
        days: Int,
        at: Long,
    ) = FeedEvent(
        id = id,
        coupleId = "couple1",
        actorId = null,
        type = FeedTypes.STREAK_MILESTONE,
        subjectType = null,
        subjectId = null,
        day = LocalDate.of(2026, 12, 16),
        payloadJson = """{"days":$days}""",
        silent = false,
        createdAt = Instant.ofEpochSecond(at),
    )

    private suspend fun kotlinx.coroutines.test.TestScope.env(): DataTestEnv {
        val env = DataTestEnv(backgroundScope)
        env.coupleSource.snapshot = COUPLE
        env.couples.refresh()
        return env
    }

    @Test
    fun refreshKeepsTheServersStreakAndCounts() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.streakSource.streak = FakeStreakDataSource.emptyStreak().copy(current = 3, longest = 5)
            env.streakSource.counts = env.streakSource.counts.copy(notesInJar = 4)
            env.streak.refresh()
            assertEquals(
                3,
                env.streak.streak.value
                    ?.current,
            )
            assertEquals(
                5,
                env.streak.streak.value
                    ?.longest,
            )
            assertEquals(
                4,
                env.streak.stats.value
                    ?.notesInJar,
            )
            env.close()
        }

    @Test
    fun aFailedFetchKeepsTheLastStreak() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.streakSource.streak = FakeStreakDataSource.emptyStreak().copy(current = 7)
            env.streak.refresh()
            env.streakSource.failWith = IllegalStateException("offline")
            env.streak.refresh()
            assertEquals(
                7,
                env.streak.streak.value
                    ?.current,
            )
            env.close()
        }

    @Test
    fun aMilestonePlaysOnceAndANewerOneAgain() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            assertNull(env.streak.streak.value)
            env.feedSource.events = listOf(milestone("m7", days = 7, at = 1_000))
            env.feed.refreshLatest("couple1")
            assertTrue(env.streak.takeMilestoneCelebration())
            assertFalse(env.streak.takeMilestoneCelebration())

            env.feedSource.events =
                listOf(milestone("m30", days = 30, at = 2_000), milestone("m7", days = 7, at = 1_000))
            env.feed.refreshLatest("couple1")
            assertTrue(env.streak.takeMilestoneCelebration())
            assertFalse(env.streak.takeMilestoneCelebration())
            env.close()
        }

    @Test
    fun noMilestoneNoCelebration() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            assertFalse(env.streak.takeMilestoneCelebration())
            env.close()
        }

    @Test
    fun aMilestoneArrivalIsCountedForHome() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val before = env.streak.milestoneArrivals.value
            env.streak.onMilestone()
            assertEquals(before + 1, env.streak.milestoneArrivals.value)
            env.close()
        }
}
