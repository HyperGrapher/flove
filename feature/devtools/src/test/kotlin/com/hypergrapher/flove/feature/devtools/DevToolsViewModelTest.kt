package com.hypergrapher.flove.feature.devtools

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.network.FloveBackendConfig
import com.hypergrapher.flove.core.notifications.PushTokenStatus
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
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
            val vm = DevToolsViewModel(env.premium, config, env.push, FakeTokenStatus())
            assertEquals("abc.example.test", vm.state.value.backendHost)
            env.coupleSource.snapshot =
                TEST_COUPLE.copy(couple = TEST_COUPLE.couple.copy(premiumSource = PremiumSource.Test))
            vm.setTestPremium(true)
            // Wait until the switch has finished (busy clears after the premium flag flips).
            val state = vm.state.first { it.premium.isPremium && !it.busy }
            assertEquals(PremiumSource.Test, state.premium.source)
            assertEquals(listOf(true), env.premiumSource.calls)
            assertFalse(state.busy)
        }

    @Test
    fun anAccountThatIsNoTesterGetsForbiddenAndNothingChanges() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.premiumSource.tester = false
            val vm = DevToolsViewModel(env.premium, config, env.push, FakeTokenStatus())
            vm.setTestPremium(true)
            val state = vm.state.first { it.error != null }
            assertTrue(state.error is FloveError.Forbidden)
            assertFalse(state.premium.isPremium)
            vm.dismissError()
            assertEquals(null, vm.state.first { it.error == null }.error)
        }

    @Test
    fun theTestPushReachesOwnDevicesAndTheTokenShowsOnThisPhone() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.pushSource.devices = 2
            val vm = DevToolsViewModel(env.premium, config, env.push, FakeTokenStatus(configured = true, token = true))
            assertEquals(true, vm.state.first { it.pushToken != null }.pushToken)
            vm.sendTestPush()
            val state = vm.state.first { it.testPushDevices != null }
            assertEquals(2, state.testPushDevices)
            assertTrue(state.pushConfigured)
            assertEquals(listOf("testPush"), env.pushSource.calls)
        }

    @Test
    fun theServerCountShowsTheDevicesRegisteredForThisAccount() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.pushSource.registered["token-aaaaaaaaaaaa"] = "Pixel"
            env.pushSource.registered["token-bbbbbbbbbbbb"] = "Galaxy"
            val vm = DevToolsViewModel(env.premium, config, env.push, FakeTokenStatus())
            assertEquals(2, vm.state.first { it.serverDevices != null }.serverDevices)
            assertEquals(emptyList<String>(), env.pushSource.calls)
        }
}

internal class FakeTokenStatus(
    override val configured: Boolean = true,
    private val token: Boolean = true,
) : PushTokenStatus {
    override suspend fun hasToken(): Boolean = token
}
