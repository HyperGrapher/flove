package com.hypergrapher.flove.feature.rituals

import androidx.lifecycle.SavedStateHandle
import com.hypergrapher.flove.core.model.rituals.MyRating
import com.hypergrapher.flove.core.model.rituals.TonightState
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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

    private fun vm(
        env: FeatureEnv,
        handle: SavedStateHandle = SavedStateHandle(),
    ) = TonightViewModel(handle, env.rituals, env.profiles)

    // review 2026-12-19: Rate the day has no mood; Save sends the rating and the line only
    @Test
    fun saveSendsTheRatingAndTheLine() =
        runTest(main.dispatcher) {
            val env = env(TonightState(today, null, false, null, null))
            val vm = vm(env)
            backgroundScope.launch { vm.state.collect { } }
            vm.state.first { it.state != null }
            vm.selectRating(4)
            vm.setLine("Long walk")
            vm.state.first { it.rating == 4 }
            vm.save()
            vm.state.first { it.state?.myRating != null }
            assertEquals(listOf(4 to "Long walk"), env.ritualsSource.rated)
            assertTrue(env.ritualsSource.moods.isEmpty())
        }

    @Test
    fun aSavedRatingShowsItsHeartsAndLine() =
        runTest(main.dispatcher) {
            val env = env(TonightState(today, MyRating(5, "Good day"), false, null, null))
            val ui = vm(env).state.first { it.state != null }
            assertEquals(5, ui.rating)
            assertEquals("Good day", ui.line)
        }
}
