package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.datastore.UserPreferences
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.AuthDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

private val KNOWN_LIMIT: Duration = Duration.ofSeconds(15)

/** Something that holds data of the signed-in user outside Room (queued uploads, cached URLs); cleaned on sign-out. */
interface SignOutHook {
    suspend fun onUserGone()
}

/**
 * Session state for the whole app: Unknown, SignedOut, SignedIn(userId).
 *
 * The local cache belongs to one user (review H2): whenever the session ends, whatever the cause (sign-out, a revoked
 * or expired refresh token, a deleted account), and whenever a different user signs in, everything of the previous
 * user is wiped before the next screen can read it.
 */
@Singleton
class SessionRepository
    @Inject
    constructor(
        private val auth: AuthDataSource,
        private val cache: LocalCache,
        private val preferences: UserPreferences,
        @ApplicationScope scope: CoroutineScope,
        private val hooks: dagger.Lazy<Set<@JvmSuppressWildcards SignOutHook>> = dagger.Lazy { emptySet() },
    ) {
        /**
         * The auth library reports `Initializing` (our `Unknown`) every time the app goes to the background and loads
         * the stored session again when it returns. That is the same session, so once a session was known an
         * `Unknown` is ignored; only the first one (cold start) is passed on (review C1, D-171).
         */
        private val known: Flow<SessionState> = auth.sessionState.keepingKnownSession()

        val state: StateFlow<SessionState> = known.stateIn(scope, SharingStarted.Eagerly, SessionState.Unknown)

        /**
         * Waits until the stored session has been read: a push, a widget or a background job can start the process, and
         * until then nobody is signed in as far as the repositories know (M18). `Unknown` when it is still being read
         * after [limit], which is not the same as signed out: try again later (review M18 M2).
         */
        suspend fun awaitSession(limit: Duration = KNOWN_LIMIT): SessionState =
            // no timer when the answer is there already
            state.value.takeIf { it !is SessionState.Unknown }
                ?: withTimeoutOrNull(limit.toMillis()) { state.first { it !is SessionState.Unknown } }
                ?: SessionState.Unknown

        /** [awaitSession] for callers to which signed out and unknown are the same: null for both. */
        suspend fun awaitSignedIn(limit: Duration = KNOWN_LIMIT): SessionState.SignedIn? =
            awaitSession(limit) as? SessionState.SignedIn

        private val signingOutFlag = MutableStateFlow(false)

        /** True while an explicit sign-out runs; the realtime channel closes first, before the session ends. */
        val signingOut: StateFlow<Boolean> = signingOutFlag

        init {
            scope.launch {
                known.collect { onSessionChanged(it) }
            }
        }

        private suspend fun onSessionChanged(session: SessionState) {
            when (session) {
                is SessionState.SignedIn -> {
                    val owner = preferences.cacheOwner.first()
                    if (owner != null && owner != session.userId) wipeForOtherUser()
                    if (owner != session.userId) preferences.setCacheOwner(session.userId)
                }

                SessionState.SignedOut -> {
                    // Nobody has signed in on this phone since the install: there is nothing to wipe.
                    if (preferences.cacheOwner.first() != null) wipeForOtherUser()
                }

                SessionState.Unknown -> {
                    Unit
                }
            }
        }

        /** Wipes the user's data but keeps an invite link that was tapped, or a song that was shared, while signed out. */
        private suspend fun wipeForOtherUser() {
            val invite = preferences.pendingInviteCode.first()
            val song = preferences.pendingSong.first()
            runHooks()
            cache.clear()
            if (invite != null) preferences.setPendingInviteCode(invite)
            if (song != null) preferences.setPendingSong(song)
        }

        private suspend fun runHooks() {
            hooks.get().forEach { it.onUserGone() }
        }

        /**
         * Explicit sign-out: the realtime channel closes first, then the session ends (on the server if there is a
         * connection, otherwise only on this phone), then the cache is wiped. A failure leaves the user signed in.
         */
        suspend fun signOut(): Outcome<Unit> {
            signingOutFlag.value = true
            try {
                runHooks()
                val result = runCatchingFlove { auth.signOut() }
                if (result is Outcome.Success) cache.clear()
                return result
            } finally {
                signingOutFlag.value = false
            }
        }
    }

@dagger.Module
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
abstract class SignOutHooksModule {
    @dagger.multibindings.Multibinds
    abstract fun hooks(): Set<SignOutHook>

    @dagger.Binds
    @dagger.multibindings.IntoSet
    abstract fun avatarUploads(impl: AvatarUploads): SignOutHook

    @dagger.Binds
    @dagger.multibindings.IntoSet
    abstract fun memoryUploads(impl: MemoryUploads): SignOutHook

    @dagger.Binds
    @dagger.multibindings.IntoSet
    abstract fun signedUrls(impl: SignedUrls): SignOutHook
}

/** Drops an `Unknown` that comes after a session was known, and repeats of the same state. */
internal fun Flow<SessionState>.keepingKnownSession(): Flow<SessionState> =
    flow {
        var known = false
        collect { state ->
            if (state is SessionState.Unknown && known) return@collect
            if (state !is SessionState.Unknown) known = true
            emit(state)
        }
    }.distinctUntilChanged()
