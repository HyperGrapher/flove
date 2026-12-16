package com.hypergrapher.flove.core.testing

import android.content.Context
import androidx.room.Room
import com.hypergrapher.flove.core.database.FloveDatabase
import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.Profile
import com.hypergrapher.flove.core.model.ProfilePatch
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.AuthDataSource
import com.hypergrapher.flove.core.network.CoupleDataSource
import com.hypergrapher.flove.core.network.EmailCodePurpose
import com.hypergrapher.flove.core.network.FeedDataSource
import com.hypergrapher.flove.core.network.ProfileDataSource
import com.hypergrapher.flove.core.network.RealtimeDataSource
import com.hypergrapher.flove.core.network.RealtimeSignal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import java.time.Instant
import java.time.LocalDate

/** Room in memory for repository and DAO tests (Robolectric supplies the [context]). */
fun inMemoryFloveDatabase(context: Context): FloveDatabase =
    Room.inMemoryDatabaseBuilder(context, FloveDatabase::class.java).allowMainThreadQueries().build()

class FakeAuthDataSource(
    initial: SessionState = SessionState.Unknown,
) : AuthDataSource {
    val state = MutableStateFlow(initial)
    override val sessionState: Flow<SessionState> = state
    var signOutCalls = 0
    var signOutError: Throwable? = null

    /** Every call, as "name:args", so tests can assert what was sent. */
    val calls = mutableListOf<String>()

    /** Thrown by the next auth call (then cleared), to test error mapping in view models. */
    var nextError: Throwable? = null

    private fun record(call: String) {
        calls += call
        nextError?.let {
            nextError = null
            throw it
        }
    }

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
    ) = record("signUp:$email")

    override suspend fun signInWithEmail(
        email: String,
        password: String,
    ) {
        record("signIn:$email")
        state.value = SessionState.SignedIn("user-1")
    }

    override suspend fun verifyEmailCode(
        email: String,
        code: String,
        purpose: EmailCodePurpose,
    ) {
        record("verify:$email:$code:$purpose")
        state.value = SessionState.SignedIn("user-1")
    }

    override suspend fun resendSignUpCode(email: String) = record("resend:$email")

    override suspend fun sendPasswordResetCode(email: String) = record("reset:$email")

    override suspend fun updatePassword(newPassword: String) = record("updatePassword")

    override suspend fun signInWithGoogle(
        idToken: String,
        rawNonce: String,
    ) {
        record("google:$idToken:$rawNonce")
        state.value = SessionState.SignedIn("user-1")
    }

    override suspend fun signOut() {
        signOutCalls++
        signOutError?.let { throw it }
        state.value = SessionState.SignedOut
    }
}

class FakeProfileDataSource : ProfileDataSource {
    val profiles = mutableMapOf<String, Profile>()
    var error: Throwable? = null
    var fetchCalls = 0

    override suspend fun fetchProfile(userId: String): Profile? {
        fetchCalls++
        error?.let { throw it }
        return profiles[userId]
    }

    override suspend fun updateProfile(
        userId: String,
        patch: ProfilePatch,
    ): Profile {
        error?.let { throw it }
        val current = profiles.getValue(userId)
        val updated =
            current.copy(
                displayName = patch.displayName ?: current.displayName,
                locale = patch.locale ?: current.locale,
                onboardingStep = patch.onboardingStep ?: current.onboardingStep,
            )
        profiles[userId] = updated
        return updated
    }
}

class FakeCoupleDataSource : CoupleDataSource {
    var snapshot: CoupleSnapshot? = null
    var today: LocalDate = LocalDate.of(2026, 12, 16)
    var nextStart: Instant = Instant.parse("2026-12-16T23:00:00Z")
    var error: Throwable? = null
    var fetchCalls = 0

    override suspend fun fetchMyCouple(userId: String): CoupleSnapshot? {
        fetchCalls++
        error?.let { throw it }
        return snapshot
    }

    override suspend fun coupleToday(coupleId: String): LocalDate = error?.let { throw it } ?: today

    override suspend fun nextDayStart(coupleId: String): Instant = error?.let { throw it } ?: nextStart
}

class FakeFeedDataSource : FeedDataSource {
    var events: List<FeedEvent> = emptyList()
    var error: Throwable? = null
    var fetchCalls = 0

    override suspend fun fetchEvents(
        coupleId: String,
        limit: Int,
        before: Instant?,
    ): List<FeedEvent> {
        fetchCalls++
        error?.let { throw it }
        return events.filter { it.coupleId == coupleId }.take(limit)
    }
}

/** Collecting [coupleSignals] counts as an open channel; [emit] pushes a signal to every open collector. */
class FakeRealtimeDataSource : RealtimeDataSource {
    private val signals = MutableSharedFlow<RealtimeSignal>(extraBufferCapacity = 16)
    val openedFor = mutableListOf<String>()
    var activeChannels = 0
        private set

    /** The next collection fails with this error once (to test reconnecting). */
    var failNextOpen: Throwable? = null

    override fun coupleSignals(coupleId: String): Flow<RealtimeSignal> =
        flow {
            failNextOpen?.let {
                failNextOpen = null
                throw it
            }
            emitAll(signals)
        }.onStart {
            openedFor += coupleId
            activeChannels++
        }.onCompletion { activeChannels-- }

    fun emit(signal: RealtimeSignal) {
        check(signals.tryEmit(signal)) { "no collector or buffer full" }
    }
}
