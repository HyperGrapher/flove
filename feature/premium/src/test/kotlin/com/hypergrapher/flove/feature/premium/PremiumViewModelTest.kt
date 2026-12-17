package com.hypergrapher.flove.feature.premium

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.flow.first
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
class PremiumViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private suspend fun TestScope.setUp(tester: Boolean = true): Pair<PremiumViewModel, FeatureEnv> {
        val env = FeatureEnv(context, backgroundScope)
        env.devPartnerSource.tester = tester
        env.premiumSource.tester = tester
        env.coupleSource.snapshot = TEST_COUPLE
        env.couples.refresh()
        return PremiumViewModel(env.premium, env.profiles) to env
    }

    @Test
    fun aFreeCoupleIsFree() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            val state = vm.state.first { it.partnerName.isNotEmpty() }
            assertFalse(state.premium.isPremium)
            assertEquals(PremiumSource.None, state.premium.source)
            env.close()
        }

    @Test
    fun aTesterCanSwitchTestPremiumOnAndTheCoupleBecomesPremium() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            // the server flips the couple row; the app refreshes it after the call
            env.coupleSource.snapshot =
                TEST_COUPLE.copy(couple = TEST_COUPLE.couple.copy(premiumSource = PremiumSource.Test))
            vm.setTestPremium(true)
            val state = vm.state.first { it.premium.isPremium && it.partnerName.isNotEmpty() && !it.busy }
            assertEquals(PremiumSource.Test, state.premium.source)
            assertEquals(listOf(true), env.premiumSource.calls)
            assertFalse(state.busy)
            env.close()
        }

    @Test
    fun theTesterLinkShowsOnlyForTesters() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp(tester = false)
            assertFalse(vm.state.value.isTester)
            env.close()
            val (vm2, env2) = setUp(tester = true)
            assertTrue(vm2.state.first { it.isTester }.isTester)
            env2.close()
        }

    @Test
    fun aRefusedSwitchShowsTheErrorAndKeepsTheState() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp(tester = false)
            vm.setTestPremium(true)
            val state = vm.state.first { it.error != null }
            assertTrue(state.error is FloveError.Forbidden)
            assertFalse(state.premium.isPremium)
            vm.dismissError()
            assertNull(vm.state.first { it.error == null }.error)
            env.close()
        }
}
