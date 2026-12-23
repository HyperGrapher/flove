package com.hypergrapher.flove.core.notifications

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.firebase.messaging.FirebaseMessaging
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.ApplicationScope
import com.hypergrapher.flove.core.data.PushRepository
import com.hypergrapher.flove.core.data.SessionRepository
import com.hypergrapher.flove.core.data.SignOutHook
import com.hypergrapher.flove.core.datastore.UserPreferences
import com.hypergrapher.flove.core.model.SessionState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps this phone's FCM token registered for the signed-in user. Registers on sign-in and on every token refresh;
 * on sign-out the token is removed from the server and Firebase forgets it, so the next user gets a fresh one.
 * A registration that fails is retried later with WorkManager, once the network is back (review M07 M2).
 */
@Singleton
class PushTokenRegistrar
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        @ApplicationScope private val scope: CoroutineScope,
        private val config: PushConfig,
        private val session: SessionRepository,
        private val push: PushRepository,
        private val retry: PushTokenRetry,
        private val preferences: UserPreferences,
    ) : PushTokenStatus {
        private var started = false

        override val configured: Boolean get() = config.isConfigured

        /** Starts Firebase and the sign-in listener. Safe to call more than once; does nothing without config. */
        @Synchronized
        fun start() {
            if (started || !FirebaseSetup.ensure(context, config)) return
            started = true
            scope.launch {
                session.state.distinctUntilChangedBy { it is SessionState.SignedIn }.collect { state ->
                    if (state is SessionState.SignedIn && !registerCurrent()) retry.schedule()
                }
            }
        }

        /**
         * Called by the messaging service when Firebase issues a new token. Runs in the application scope, not in the
         * service's: Firebase stops the service as soon as this returns, which would cancel the registration (M1).
         */
        fun onNewToken(token: String) {
            scope.launch {
                if (session.state.value is SessionState.SignedIn) registerOrRetry(token)
            }
        }

        /**
         * Asks Firebase for this phone's token and registers it. Used on sign-in, by the retry worker and by DevTools.
         * A job may run in a process that has only just started, so it waits for the session (review M18 M2).
         * Returns false when the registration did not go through and must be tried again.
         */
        suspend fun registerCurrent(): Boolean {
            if (!FirebaseSetup.ensure(context, config)) return true
            val state = session.awaitSession()
            // signed out there is nothing to register; a session still being read is tried again
            if (state !is SessionState.SignedIn) return state == SessionState.SignedOut
            val token =
                runCatching { currentToken() }
                    .onFailure { Log.w(TAG, "FCM token unavailable: ${it.javaClass.simpleName}") }
                    .getOrNull()
            return token != null && registerOrRetry(token)
        }

        /** True when a token exists for this phone, for DevTools. */
        override suspend fun hasToken(): Boolean =
            FirebaseSetup.ensure(context, config) && runCatching { currentToken() }.getOrNull() != null

        /** Removes the token from the server (best effort: the session may already be gone) and forgets it locally. */
        suspend fun forgetToken() {
            if (!FirebaseSetup.ensure(context, config)) return
            val token = runCatching { currentToken() }.getOrNull()
            if (token != null) push.unregisterToken(token)
            runCatching { FirebaseMessaging.getInstance().deleteToken().await() }
        }

        /** Registers the token; a failure is queued for a retry and reported as false. */
        private suspend fun registerOrRetry(token: String): Boolean {
            val registered = register(token) is Outcome.Success
            if (!registered) retry.schedule()
            return registered
        }

        /** The token, and with it whether this phone has a widget (review M18 M1). */
        private suspend fun register(token: String): Outcome<Unit> {
            val registered = push.registerToken(token, deviceLabel())
            if (registered !is Outcome.Success) return registered
            return push.setTokenWidgets(token, preferences.widgetsPlaced.first())
        }

        private suspend fun currentToken(): String? = FirebaseMessaging.getInstance().token.await()

        private fun deviceLabel(): String = listOf(Build.MANUFACTURER, Build.MODEL).joinToString(" ").take(MAX_LABEL)

        private companion object {
            const val MAX_LABEL = 60
            const val TAG = "PushTokenRegistrar"
        }
    }

/** Signing out removes this phone's push token (see [PushTokenRegistrar.forgetToken]). */
class PushTokenSignOutHook
    @Inject
    constructor(
        private val registrar: dagger.Lazy<PushTokenRegistrar>,
    ) : SignOutHook {
        override suspend fun onUserGone() {
            registrar.get().forgetToken()
        }
    }
