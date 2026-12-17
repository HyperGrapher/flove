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
import com.hypergrapher.flove.core.model.SessionState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Keeps this phone's FCM token registered for the signed-in user. Registers on sign-in and on every token refresh;
 * on sign-out the token is removed from the server and Firebase forgets it, so the next user gets a fresh one.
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
                    if (state is SessionState.SignedIn) registerCurrent()
                }
            }
        }

        /** Called by the messaging service when Firebase issues a new token. */
        suspend fun onNewToken(token: String) {
            if (session.state.value !is SessionState.SignedIn) return
            register(token)
        }

        /** Asks Firebase for this phone's token and registers it. Used on sign-in and by DevTools. */
        suspend fun registerCurrent() {
            if (!FirebaseSetup.ensure(context, config)) return
            runCatching { currentToken() }
                .onFailure { Log.w(TAG, "FCM token unavailable: ${it.javaClass.simpleName}") }
                .onSuccess { token -> token?.let { register(it) } }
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

        private suspend fun register(token: String): Outcome<Unit> = push.registerToken(token, deviceLabel())

        private suspend fun currentToken(): String? =
            suspendCancellableCoroutine { continuation ->
                FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        continuation.resume(task.result)
                    } else {
                        continuation.resumeWithException(task.exception ?: IllegalStateException("token"))
                    }
                }
            }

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
