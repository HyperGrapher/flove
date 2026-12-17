package com.hypergrapher.flove.feature.devtools

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.network.FloveBackendConfig
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DevToolsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val config = FloveBackendConfig(url = "https://abc.example.test", publishableKey = "k")

    @Test
    fun theSwitchTurnsTestPremiumOnForTheCouple() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.couples.refresh()
            val vm = DevToolsViewModel(env.premium, config)
            assertEquals("abc.example.test", vm.state.value.backendHost)
            env.coupleSource.snapshot =
                TEST_COUPLE.copy(couple = TEST_COUPLE.couple.copy(premiumSource = PremiumSource.Test))
            vm.setTestPremium(true)
            val state = vm.state.first { it.premium.isPremium }
            assertEquals(PremiumSource.Test, state.premium.source)
            assertEquals(listOf(true), env.premiumSource.calls)
            assertFalse(state.busy)
            env.close()
        }

    @Test
    fun anAccountThatIsNoTesterGetsForbiddenAndNothingChanges() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.premiumSource.tester = false
            val vm = DevToolsViewModel(env.premium, config)
            vm.setTestPremium(true)
            val state = vm.state.first { it.error != null }
            assertTrue(state.error is FloveError.Forbidden)
            assertFalse(state.premium.isPremium)
            vm.dismissError()
            assertEquals(null, vm.state.first { it.error == null }.error)
            env.close()
        }
}
