package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.rituals.FeelingsState
import com.hypergrapher.flove.core.model.rituals.OwnDayRating
import com.hypergrapher.flove.core.testing.FakeRitualsDataSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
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
            val result = repo.rate(4, "Quiet walk")

            assertTrue(result is Outcome.Success)
            assertEquals(listOf(4 to "Quiet walk"), source.rated)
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

    // review 2026-12-19: feelings are separate from rating the day and expire without a refresh
    private val noon = java.time.Instant.parse("2026-12-18T12:00:00Z")

    private fun feeling(
        mood: String,
        hours: Long,
    ) = com.hypergrapher.flove.core.model.rituals
        .Feeling(mood, noon, noon.plusSeconds(hours * 3600))

    @Test
    fun sharingAFeelingReplacesTheOldOne() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val source = FakeRitualsDataSource().withToday().apply { shareAt = noon }
            val repo = RitualsRepository(source, env.db.ritualsDao(), env.session, backgroundScope)

            assertTrue(repo.shareFeeling("tired") is Outcome.Success)
            assertEquals(
                "tired",
                repo.feelings.value
                    ?.mine
                    ?.mood,
            )
            assertTrue(repo.shareFeeling("excited") is Outcome.Success)
            assertEquals(
                "excited",
                repo.feelings.value
                    ?.mine
                    ?.mood,
            )
            assertEquals(listOf("tired", "excited"), source.moods)
            // rating the day touches no feeling
            repo.rate(4, "fine")
            assertEquals(
                "excited",
                repo.feelings.value
                    ?.mine
                    ?.mood,
            )
        }

    @Test
    fun stopSharingEndsMyFeelingAtOnce() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val source = FakeRitualsDataSource().withToday().apply { shareAt = noon }
            val repo = RitualsRepository(source, env.db.ritualsDao(), env.session, backgroundScope)
            repo.shareFeeling("calm")
            assertTrue(repo.stopSharing() is Outcome.Success)
            assertNull(repo.feelings.value?.mine)
        }

    @Test
    fun refreshFetchesThePartnersFeeling() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val source = FakeRitualsDataSource().withToday()
            source.feelingsNow = FeelingsState(partner = feeling("sad", 5))
            val repo = RitualsRepository(source, env.db.ritualsDao(), env.session, backgroundScope)
            repo.refresh()
            assertEquals(
                "sad",
                repo.feelings.value
                    ?.partner
                    ?.mood,
            )
        }

    @Test
    fun aFeelingDisappearsAtItsExpiryWithoutARefresh() =
        // a standard dispatcher: the flow's inner coroutines run on runCurrent/advanceTimeBy
        runTest {
            val env = env()
            val source = FakeRitualsDataSource().withToday()
            // the partner shared 10 hours ago: 2 of its 12 hours are left; mine has 5 hours left
            source.feelingsNow = FeelingsState(mine = feeling("calm", 5), partner = feeling("sad", 2))
            val repo = RitualsRepository(source, env.db.ritualsDao(), env.session, backgroundScope)
            runCurrent() // let the sign-out watcher settle before the first refresh
            repo.refresh()
            val start = testScheduler.currentTime
            val clock =
                com.hypergrapher.flove.core.common
                    .Clock { noon.plusMillis(testScheduler.currentTime - start) }
            val seen = mutableListOf<FeelingsState>()
            backgroundScope.launch { repo.activeFeelings(clock).toList(seen) }
            runCurrent()
            runCurrent()
            assertEquals(listOf("calm", "sad"), seen.last().let { listOfNotNull(it.mine?.mood, it.partner?.mood) })
            advanceTimeBy(2 * 3600_000L + 1_000)
            assertNull(seen.last().partner)
            assertEquals("calm", seen.last().mine?.mood)
            advanceTimeBy(3 * 3600_000L + 1_000)
            assertEquals(FeelingsState(), seen.last())
        }

    @Test
    fun askingHowTheyAreIsNotANudge() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val source = FakeRitualsDataSource().withToday()
            val repo = RitualsRepository(source, env.db.ritualsDao(), env.session, backgroundScope)
            assertTrue(repo.askFeeling() is Outcome.Success)
            assertEquals(1, source.asks)
            assertEquals(0, source.nudges)
        }
}
