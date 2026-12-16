package com.hypergrapher.flove.feature.auth

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.network.FloveBackendConfig
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WelcomeViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun providerOf(result: GoogleResult) =
        object : GoogleIdTokenProvider {
            override suspend fun request(
                context: Context,
                webClientId: String,
            ) = result
        }

    @Test
    fun cancelShowsNoError() =
        runTest(main.dispatcher) {
            val env = AuthTestEnv(backgroundScope)
            val config = FloveBackendConfig("https://x.test", "k", googleWebClientId = "web-id")
            val vm = WelcomeViewModel(env.repository, providerOf(GoogleResult.Cancelled), config)
            vm.onEvent(WelcomeEvent.GoogleClicked(context))
            assertNull(vm.state.value.googleProblem)
            assertFalse(vm.state.value.googleLoading)
            assertEquals(emptyList<String>(), env.source.calls)
        }

    @Test
    fun noGoogleAccountShowsAMessage() =
        runTest(main.dispatcher) {
            val env = AuthTestEnv(backgroundScope)
            val config = FloveBackendConfig("https://x.test", "k", googleWebClientId = "web-id")
            val vm = WelcomeViewModel(env.repository, providerOf(GoogleResult.NoAccount), config)
            vm.onEvent(WelcomeEvent.GoogleClicked(context))
            assertEquals(GoogleProblem.NoAccount, vm.state.value.googleProblem)
        }

    @Test
    fun tokenGoesToSupabaseWithTheRawNonce() =
        runTest(main.dispatcher) {
            val env = AuthTestEnv(backgroundScope)
            val config = FloveBackendConfig("https://x.test", "k", googleWebClientId = "web-id")
            val vm = WelcomeViewModel(env.repository, providerOf(GoogleResult.Success("tok", "raw")), config)
            vm.onEvent(WelcomeEvent.GoogleClicked(context))
            assertEquals(listOf("google:tok:raw"), env.source.calls)
        }

    @Test
    fun googleIsUnavailableWithoutAWebClientId() =
        runTest(main.dispatcher) {
            val env = AuthTestEnv(backgroundScope)
            val vm =
                WelcomeViewModel(
                    env.repository,
                    providerOf(GoogleResult.Failed),
                    FloveBackendConfig("https://x.test", "k"),
                )
            assertFalse(vm.state.value.googleAvailable)
            vm.onEvent(WelcomeEvent.GoogleClicked(context))
            assertEquals(emptyList<String>(), env.source.calls)
        }
}
