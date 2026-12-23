package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.network.AccountDataSource
import com.hypergrapher.flove.core.network.AccountInfo
import com.hypergrapher.flove.core.network.AuthDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/** The account was deleted: the goodbye screen shows until it is closed, whatever the session does meanwhile. */
@Singleton
class Farewell
    @Inject
    constructor() {
        private val pending = MutableStateFlow(false)
        val isPending: StateFlow<Boolean> = pending

        fun mark() {
            pending.value = true
        }

        fun consume() {
            pending.value = false
        }
    }

/** My account itself: how I sign in, the export of my data, and its end (M17). */
@Singleton
class AccountRepository
    @Inject
    constructor(
        private val auth: AuthDataSource,
        private val source: AccountDataSource,
        private val session: SessionRepository,
        private val farewell: Farewell,
    ) {
        suspend fun info(): Outcome<AccountInfo?> = runCatchingFlove { auth.account() }

        /** Proves who I am with my password. The server checks the time of this sign-in before it deletes anything. */
        suspend fun confirmPassword(password: String): Outcome<Unit> =
            runCatchingFlove { auth.signInWithEmail(currentAccount().email, password) }

        /**
         * The same with Google. The token is looked at first: signing in with somebody else's Google account would
         * switch this phone to that account.
         */
        suspend fun confirmGoogle(
            idToken: String,
            rawNonce: String,
        ): Outcome<Unit> =
            when (val mine = runCatchingFlove { currentAccount().googleId }) {
                is Outcome.Failure -> {
                    mine
                }

                is Outcome.Success -> {
                    if (mine.value == null || GoogleTokens.subject(idToken) != mine.value) {
                        Outcome.Failure(FloveError.Forbidden)
                    } else {
                        runCatchingFlove { auth.signInWithGoogle(idToken, rawNonce) }
                    }
                }
            }

        /** My data as a JSON file, its bytes. */
        suspend fun export(): Outcome<ByteArray> = runCatchingFlove { source.download(source.requestExport()) }

        /** Deletes the account and everything only I own, then ends the session on this phone. */
        suspend fun delete(): Outcome<Unit> {
            val result = runCatchingFlove { source.deleteAccount() }
            if (result is Outcome.Success) {
                farewell.mark()
                session.signOut()
            }
            return result
        }

        private suspend fun currentAccount(): AccountInfo = checkNotNull(auth.account()) { "signed out" }
    }

/** Reads whose Google ID token it is. Only to compare it with my own account: Google's signature is not checked. */
internal object GoogleTokens {
    private val subject = Regex("\"sub\"\\s*:\\s*\"([^\"]+)\"")

    fun subject(idToken: String): String? {
        val payload = idToken.split('.').getOrNull(1) ?: return null
        return runCatching { String(Base64.getUrlDecoder().decode(payload)) }
            .getOrNull()
            ?.let { subject.find(it)?.groupValues?.get(1) }
    }
}
