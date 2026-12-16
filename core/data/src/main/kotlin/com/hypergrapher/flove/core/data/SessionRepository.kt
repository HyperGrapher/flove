package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.AuthDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** Session state for the whole app: Unknown, SignedOut, SignedIn(userId). */
@Singleton
class SessionRepository
    @Inject
    constructor(
        private val auth: AuthDataSource,
        private val cache: LocalCache,
        @ApplicationScope scope: CoroutineScope,
    ) {
        val state: StateFlow<SessionState> =
            auth.sessionState.stateIn(scope, SharingStarted.Eagerly, SessionState.Unknown)

        /** Clears the local cache first so no data of this user is left even if the network call fails. */
        suspend fun signOut(): Outcome<Unit> {
            cache.clear()
            return runCatchingFlove { auth.signOut() }
        }
    }
