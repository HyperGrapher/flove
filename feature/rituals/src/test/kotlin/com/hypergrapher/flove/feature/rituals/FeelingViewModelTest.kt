package com.hypergrapher.flove.feature.rituals

import com.hypergrapher.flove.core.designsystem.Mood
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class FeelingViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context =
        androidx.test.core.app.ApplicationProvider
            .getApplicationContext<android.content.Context>()

    private suspend fun TestScope.env(): FeatureEnv {
        val env = FeatureEnv(context, backgroundScope)
        env.coupleSource.snapshot = TEST_COUPLE
        env.profiles.refreshMe()
        env.couples.refresh()
        env.ritualsSource.shareAt = env.clock.now()
        return env
    }

    private fun vm(env: FeatureEnv) = FeelingViewModel(env.rituals, env.profiles, env.clock)

    @Test
    fun oneTapSharesTheMoodAndTheSheetClosesAfterwards() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = vm(env)
            backgroundScope.launch { vm.state.collect { } }
            var done = false
            vm.share(Mood.Tired) { done = true }
            vm.state.first { it.mine != null }
            assertTrue(done)
            assertEquals(listOf("tired"), env.ritualsSource.moods)
            assertEquals(
                "tired",
                vm.state.value.mine
                    ?.mood,
            )
            assertEquals("Deniz", vm.state.value.partnerName)
        }

    @Test
    fun stopSharingEndsTheFeelingAndSendsNothing() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = vm(env)
            backgroundScope.launch { vm.state.collect { } }
            vm.share(Mood.MissYou) {}
            vm.state.first { it.mine != null }
            var stopped = false
            vm.stop { stopped = true }
            vm.state.first { it.mine == null }
            assertTrue(stopped)
            assertEquals(1, env.ritualsSource.moods.size)
        }

    @Test
    fun aFailedShareKeepsTheSheetOpenAndShowsTheError() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = vm(env)
            backgroundScope.launch { vm.state.collect { } }
            env.ritualsSource.failWith = IllegalStateException("FLOVE:BOOM")
            var done = false
            vm.share(Mood.Calm) { done = true }
            vm.state.first { it.failed }
            assertFalse(done)
            assertNull(vm.state.value.mine)
        }
}
