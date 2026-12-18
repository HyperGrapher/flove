package com.hypergrapher.flove.feature.rituals

import com.hypergrapher.flove.core.model.rituals.MoodEntry
import com.hypergrapher.flove.core.model.rituals.MyRating
import com.hypergrapher.flove.core.model.rituals.TonightState
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TonightViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context =
        androidx.test.core.app.ApplicationProvider
            .getApplicationContext<android.content.Context>()

    // the clock of the feature tests is 2026-12-16 18:00 in Berlin, so the couple's today is the 16th
    private val today = LocalDate.of(2026, 12, 16)

    private suspend fun TestScope.env(state: TonightState): FeatureEnv {
        val env = FeatureEnv(context, backgroundScope)
        env.coupleSource.snapshot = TEST_COUPLE
        env.profiles.refreshMe()
        env.couples.refresh()
        env.ritualsSource.state = state
        return env
    }

    private fun vm(env: FeatureEnv) = TonightViewModel(env.rituals, env.profiles, env.couples)

    // H4: yesterday's mood is not offered again, and Save must not send it as today's
    @Test
    fun yesterdaysMoodIsNotPreselectedAndSaveSendsNoMood() =
        runTest(main.dispatcher) {
            val yesterdayEvening = Instant.parse("2026-12-15T20:00:00Z")
            val env = env(TonightState(today, null, false, null, null, MoodEntry("tired", yesterdayEvening), null))
            val vm = vm(env)
            backgroundScope.launch { vm.state.collect { } }
            val ui = vm.state.first { it.state != null }
            assertNull(ui.mood)
            vm.selectRating(4)
            vm.state.first { it.rating == 4 }
            vm.save()
            vm.state.first { it.state?.myRating != null }
            assertEquals(listOf(Triple(4, null, null)), env.ritualsSource.rated)
        }

    @Test
    fun aMoodSetTodayIsPreselected() =
        runTest(main.dispatcher) {
            val thisMorning = Instant.parse("2026-12-16T08:00:00Z")
            val env = env(TonightState(today, null, false, null, null, MoodEntry("calm", thisMorning), null))
            val ui = vm(env).state.first { it.state != null }
            assertEquals("Calm", ui.mood?.name)
        }

    @Test
    fun theMoodOfTodaysRatingIsShown() =
        runTest(main.dispatcher) {
            val env = env(TonightState(today, MyRating(5, null, "happy"), false, null, null, null, null))
            val ui = vm(env).state.first { it.state != null }
            assertEquals("Happy", ui.mood?.name)
        }
}
