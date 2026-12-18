package com.hypergrapher.flove.feature.home

import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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

    /** Review M09 M3: the couple day starts at midnight in Berlin; one minute before it, Home asks again at the boundary. */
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
                )
            val before = env.ritualsSource.tonightCalls
            vm.onStart()
            env.rituals.tonight.first { it != null }
            assertEquals(before + 1, env.ritualsSource.tonightCalls)
        }
}
