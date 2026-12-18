package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.rituals.OwnDayRating
import com.hypergrapher.flove.core.testing.FakeRitualsDataSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** M09: Tonight's repository: the server's state, my own ratings kept for "Needs you", and the nudge count. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class RitualsRepositoryTest {
    // the fixed clock is 2026-12-16 18:00 in Berlin, so the couple's today is the 16th
    private val today = LocalDate.of(2026, 12, 16)

    private suspend fun kotlinx.coroutines.test.TestScope.env(): DataTestEnv {
        val env = DataTestEnv(backgroundScope)
        env.coupleSource.snapshot = COUPLE
        env.couples.refresh()
        return env
    }

    private fun FakeRitualsDataSource.withToday() = apply { state = state.copy(day = today) }

    @Test
    fun ratingKeepsMyOwnRatingForNeedsYou() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val source = FakeRitualsDataSource().withToday()
            val repo = RitualsRepository(source, env.db.ritualsDao(), env.session, backgroundScope)
            val result = repo.rate(4, "Quiet walk", "calm")

            assertTrue(result is Outcome.Success)
            assertEquals(listOf(Triple(4, "Quiet walk", "calm")), source.rated)
            val days = repo.observeMyRatedDays(ME.id).first()
            assertEquals(setOf(today), days)
        }

    @Test
    fun refreshKeepsYesterdayAndTodayAndPrunesOlderDays() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val source = FakeRitualsDataSource().withToday()
            source.ratingsByDay[today] = OwnDayRating(today, 5, null, null)
            source.ratingsByDay[today.minusDays(1)] = OwnDayRating(today.minusDays(1), 3, null, null)
            source.ratingsByDay[today.minusDays(5)] = OwnDayRating(today.minusDays(5), 2, null, null)
            val repo = RitualsRepository(source, env.db.ritualsDao(), env.session, backgroundScope)

            repo.refresh()

            // the server returns the window; the cache keeps yesterday and today only
            val days = repo.observeMyRatedDays(ME.id).first()
            assertEquals(setOf(today, today.minusDays(1)), days)
        }

    @Test
    fun aNudgeSetsTodaysCountFromTheServerAnswer() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val source = FakeRitualsDataSource().withToday()
            val repo = RitualsRepository(source, env.db.ritualsDao(), env.session, backgroundScope)

            val result = repo.sendNudge()

            assertTrue(result is Outcome.Success)
            assertEquals(1, source.nudges)
            assertEquals(1, repo.nudgesToday.value)
        }

    @Test
    fun aRefusedNudgeKeepsTheLimitKindForTheScreen() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val source = FakeRitualsDataSource().withToday()
            source.failWith = IllegalStateException("FLOVE:LIMIT_REACHED:nudge_pace")
            val repo = RitualsRepository(source, env.db.ritualsDao(), env.session, backgroundScope)

            val result = repo.sendNudge()

            assertEquals(
                FloveError.LimitReached("nudge_pace"),
                (result as Outcome.Failure).error,
            )
        }

    @Test
    fun tonightIsNullUntilTheFirstRefresh() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val repo =
                RitualsRepository(
                    FakeRitualsDataSource().withToday(),
                    env.db.ritualsDao(),
                    env.session,
                    backgroundScope,
                )
            assertNull(repo.tonight.value)
            repo.refresh()
            assertEquals(today, repo.tonight.value?.day)
        }
}
