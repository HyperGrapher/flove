package com.hypergrapher.flove.core.notifications

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.testing.FeatureEnv
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Review M07 M1 and M2: a new token is registered in the app scope, and a failed registration is queued again. */
@RunWith(RobolectricTestRunner::class)
class PushTokenRegistrarTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private class CountingRetry : PushTokenRetry {
        var scheduled = 0

        override fun schedule() {
            scheduled++
        }
    }

    @Test
    fun aNewTokenIsRegisteredForTheSignedInAccount() =
        runTest {
            val env = FeatureEnv(context, backgroundScope)
            val retry = CountingRetry()
            val registrar = registrar(env, retry)
            env.session.state.first { it is SessionState.SignedIn }

            registrar.onNewToken(TOKEN)
            advanceUntilIdle()

            assertEquals(listOf("register:$TOKEN", "widgets:$TOKEN:false"), env.pushSource.calls)
            assertEquals(0, retry.scheduled)
        }

    @Test
    fun aFailedRegistrationIsQueuedForAnotherTry() =
        runTest {
            val env = FeatureEnv(context, backgroundScope)
            val retry = CountingRetry()
            val registrar = registrar(env, retry)
            env.session.state.first { it is SessionState.SignedIn }
            env.pushSource.nextError = IllegalStateException("offline")

            registrar.onNewToken(TOKEN)
            advanceUntilIdle()

            assertEquals(1, retry.scheduled)
            assertFalse(env.pushSource.registered.containsKey(TOKEN))
        }

    @Test
    fun aTokenThatArrivesWhileSignedOutIsNotRegisteredAndNotQueued() =
        runTest {
            val env = FeatureEnv(context, backgroundScope, signedIn = false)
            val retry = CountingRetry()
            val registrar = registrar(env, retry)

            registrar.onNewToken(TOKEN)
            advanceUntilIdle()

            assertEquals(emptyList<String>(), env.pushSource.calls)
            assertEquals(0, retry.scheduled)
        }

    // review M18 M1: the server learns with every registration whether this phone has a widget
    @Test
    fun theWidgetFlagGoesAlongWithTheToken() =
        runTest {
            val env = FeatureEnv(context, backgroundScope)
            val registrar = registrar(env, CountingRetry())
            env.session.state.first { it is SessionState.SignedIn }
            env.preferences.setWidgetsPlaced(true)

            registrar.onNewToken(TOKEN)
            advanceUntilIdle()

            assertEquals(true, env.pushSource.widgetFlags[TOKEN])
        }

    private fun TestScope.registrar(
        env: FeatureEnv,
        retry: PushTokenRetry,
    ) = PushTokenRegistrar(
        context = context,
        scope = this,
        config = PushConfig(appId = "app", apiKey = "key", projectId = "project", senderId = "sender"),
        session = env.session,
        push = env.push,
        retry = retry,
        preferences = env.preferences,
    )

    private companion object {
        const val TOKEN = "token-new-123456"
    }
}
