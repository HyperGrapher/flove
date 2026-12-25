package com.hypergrapher.flove.feature.home

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context =
        androidx.test.core.app.ApplicationProvider
            .getApplicationContext<android.content.Context>()

    @Test
    fun showsBothNamesAndTheDaysTogether() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.profiles.refreshMe()
            env.couples.refresh()
            val vm =
                HomeViewModel(
                    env.profiles,
                    env.couples,
                    env.celebration,
                    env.signedUrls,
                    env.questions,
                    env.clock,
                    env.rituals,
                    com.hypergrapher.flove.core.notifications
                        .PendingOpen(),
                    env.streak,
                    env.memories,
                    env.gamesLive,
                    env.spotifyAccount,
                )
            val state =
                vm.state.first {
                    it.myName.isNotEmpty() && it.partnerName.isNotEmpty() &&
                        it.daysTogether != null
                }
            assertEquals("Ada", state.myName)
            assertEquals("Deniz", state.partnerName)
            assertEquals(TEST_COUPLE.couple.togetherSince, state.togetherSince)
        }

    @Test
    fun todayCardFollowsTheProgressOfBoth() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.profiles.refreshMe()
            env.couples.refresh()
            env.questionsSource.partnerAnswers("q1", choice = 0)
            val vm =
                HomeViewModel(
                    env.profiles,
                    env.couples,
                    env.celebration,
                    env.signedUrls,
                    env.questions,
                    env.clock,
                    env.rituals,
                    com.hypergrapher.flove.core.notifications
                        .PendingOpen(),
                    env.streak,
                    env.memories,
                    env.gamesLive,
                    env.spotifyAccount,
                )
            val today = vm.state.first { it.today != null }.today!!
            assertEquals(com.hypergrapher.flove.core.model.TodayCardState.Start, today.state)
            assertEquals(1, today.partnerCount)
            assertEquals(4, today.total)

            env.questions.submit(
                env.questions
                    .observeToday()
                    .first()!!
                    .items[0],
                1,
                null,
            )
            val after = vm.state.first { it.today?.myCount == 1 }.today!!
            assertEquals(
                com.hypergrapher.flove.core.model.TodayCardState
                    .Continue(1, 4),
                after.state,
            )
        }

    /** Review M09 M3: the couple day starts at midnight in Berlin; one minute before it, Home asks again. */
    @Test
    fun ritualsAreFetchedAgainWhenTheCoupleDayChanges() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.profiles.refreshMe()
            env.couples.refresh()
            env.clock.current = java.time.Instant.parse("2026-12-18T22:59:00Z")
            val vm =
                HomeViewModel(
                    env.profiles,
                    env.couples,
                    env.celebration,
                    env.signedUrls,
                    env.questions,
                    env.clock,
                    env.rituals,
                    com.hypergrapher.flove.core.notifications
                        .PendingOpen(),
                    env.streak,
                    env.memories,
                    env.gamesLive,
                    env.spotifyAccount,
                )
            backgroundScope.launch { vm.state.collect {} }
            delay(30_000)
            val before = env.ritualsSource.tonightCalls
            delay(40_000)
            env.rituals.tonight.first { it != null }
            assertTrue(env.ritualsSource.tonightCalls > before)
        }

    @Test
    fun onStartFetchesRitualsAgain() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.profiles.refreshMe()
            env.couples.refresh()
            val vm =
                HomeViewModel(
                    env.profiles,
                    env.couples,
                    env.celebration,
                    env.signedUrls,
                    env.questions,
                    env.clock,
                    env.rituals,
                    com.hypergrapher.flove.core.notifications
                        .PendingOpen(),
                    env.streak,
                    env.memories,
                    env.gamesLive,
                    env.spotifyAccount,
                )
            val before = env.ritualsSource.tonightCalls
            vm.onStart()
            env.rituals.tonight.first { it != null }
            assertEquals(before + 1, env.ritualsSource.tonightCalls)
        }

    // review design polish L2: nothing but the time changes
    @Test
    fun theHourMovesOnWhileHomeStaysOpen() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.profiles.refreshMe()
            env.couples.refresh()
            val start =
                java.time.LocalDate
                    .of(2026, 12, 16)
                    .atTime(17, 59)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toInstant()
            // a clock that runs with the test's time, so the view model's waits end when they should
            val vm = homeVm(env, Clock { start.plusMillis(testScheduler.currentTime) })
            backgroundScope.launch { vm.state.collect {} }
            vm.state.first { it.hour == 17 }
            vm.state.first { it.hour == 18 }
        }

    // review design polish L3
    @Test
    fun openedAnswersReachTheHero() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.profiles.refreshMe()
            env.couples.refresh()
            val vm = homeVm(env)
            backgroundScope.launch { vm.state.collect {} }
            val before = vm.state.first { it.today != null }.today!!
            assertFalse(before.answersSeen)
            env.preferences.setOpenedAnswersSet("set1")
            vm.state.first { it.today?.answersSeen == true }
        }

    private fun homeVm(
        env: FeatureEnv,
        clock: Clock = env.clock,
    ) = HomeViewModel(
        env.profiles,
        env.couples,
        env.celebration,
        env.signedUrls,
        env.questions,
        clock,
        env.rituals,
        com.hypergrapher.flove.core.notifications
            .PendingOpen(),
        env.streak,
        env.memories,
        env.gamesLive,
        env.spotifyAccount,
    )

    // review 2026-12-19: Ask how they are is its own question, not the nudge
    @Test
    fun askHowTheyAreAsksAndSendsNoNudge() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.profiles.refreshMe()
            env.couples.refresh()
            val vm = homeVm(env)
            val answer = async { vm.askFeedback.first() }
            main.dispatcher.scheduler.runCurrent()
            vm.askFeeling()
            assertEquals(AskFeedback.Asked, answer.await())
            assertEquals(1, env.ritualsSource.asks)
            assertEquals(0, env.ritualsSource.nudges)
        }

    @Test
    fun aSecondAskWithinTheHourIsTooSoon() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.profiles.refreshMe()
            env.couples.refresh()
            val vm = homeVm(env)
            val answer = async { vm.askFeedback.first() }
            main.dispatcher.scheduler.runCurrent()
            env.ritualsSource.failWith = IllegalStateException("FLOVE:LIMIT_REACHED:ask_pace")
            vm.askFeeling()
            assertEquals(AskFeedback.TooSoon, answer.await())
        }

    @Test
    fun theHomeStateCarriesThePartnersActiveFeeling() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.profiles.refreshMe()
            env.couples.refresh()
            val now = env.clock.now()
            env.ritualsSource.feelingsNow =
                com.hypergrapher.flove.core.model.rituals.FeelingsState(
                    partner =
                        com.hypergrapher.flove.core.model.rituals
                            .Feeling("tired", now, now.plusSeconds(3600)),
                )
            val vm = homeVm(env)
            backgroundScope.launch { vm.state.collect {} }
            vm.onStart()
            val state = vm.state.first { it.feelings.partner != null }
            assertEquals("tired", state.feelings.partner?.mood)
        }
}
