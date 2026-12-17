package com.hypergrapher.flove.core.testing

import android.content.Context
import androidx.room.Room
import com.hypergrapher.flove.core.database.FloveDatabase
import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.DevActionResult
import com.hypergrapher.flove.core.model.DevPartnerStatus
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.Invite
import com.hypergrapher.flove.core.model.InvitePreview
import com.hypergrapher.flove.core.model.Profile
import com.hypergrapher.flove.core.model.ProfilePatch
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.AuthDataSource
import com.hypergrapher.flove.core.network.CoupleDataSource
import com.hypergrapher.flove.core.network.DevPartnerDataSource
import com.hypergrapher.flove.core.network.EmailCodePurpose
import com.hypergrapher.flove.core.network.FeedDataSource
import com.hypergrapher.flove.core.network.FloveServerException
import com.hypergrapher.flove.core.network.PairingDataSource
import com.hypergrapher.flove.core.network.ProfileDataSource
import com.hypergrapher.flove.core.network.RealtimeDataSource
import com.hypergrapher.flove.core.network.RealtimeSignal
import com.hypergrapher.flove.core.network.StorageDataSource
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
                avatarPath = patch.avatarPath ?: current.avatarPath,
            )
        profiles[userId] = updated
        return updated
    }

    /** The user the next [setOnboardingStep] / [setTogetherSince] calls act on (the signed-in user). */
    var me: String = "user-1"
    val stepCalls = mutableListOf<Int>()

    override suspend fun setOnboardingStep(step: Int): Int {
        error?.let { throw it }
        stepCalls += step
        val current = profiles[me] ?: return step
        val stored = maxOf(current.onboardingStep, step)
        profiles[me] = current.copy(onboardingStep = stored)
        return stored
    }

    override suspend fun setTogetherSince(day: LocalDate?) {
        error?.let { throw it }
        profiles[me]?.let { profiles[me] = it.copy(togetherSince = day) }
    }
}

class FakePairingDataSource : PairingDataSource {
    var invite: Invite? = null
    var nextCode = "ABC234"
    var error: Throwable? = null
    val calls = mutableListOf<String>()

    /** What `previewInvite` returns for a code; unknown codes fail with [FloveServerException] INVITE_INVALID. */
    val previews = mutableMapOf<String, InvitePreview>()

    /** Called when `acceptInvite` succeeds, so a test can change the couple the fake backend returns. */
    var onAccepted: (String) -> Unit = {}

    override suspend fun currentInvite(userId: String): Invite? {
        calls += "current"
        error?.let { throw it }
        return invite
    }

    override suspend fun createInvite(): Invite {
        calls += "create"
        error?.let { throw it }
        return Invite(nextCode, Instant.parse("2026-12-17T10:00:00Z")).also { invite = it }
    }

    override suspend fun previewInvite(code: String): InvitePreview {
        calls += "preview:$code"
        error?.let { throw it }
        return previews[code] ?: throw FloveServerException("INVITE_INVALID")
    }

    override suspend fun acceptInvite(code: String) {
        calls += "accept:$code"
        error?.let { throw it }
        if (code !in previews) throw FloveServerException("INVITE_INVALID")
        onAccepted(code)
    }

    override suspend fun unpair() {
        calls += "unpair"
        error?.let { throw it }
    }
}

class FakeStorageDataSource : StorageDataSource {
    val uploaded = mutableMapOf<String, ByteArray>()
    val deleted = mutableListOf<String>()
    var uploadError: Throwable? = null
    var signCalls = 0

    override suspend fun uploadAvatar(
        path: String,
        bytes: ByteArray,
    ) {
        uploadError?.let { throw it }
        uploaded[path] = bytes
    }

    override suspend fun deleteAvatar(path: String) {
        deleted += path
        uploaded.remove(path)
    }

    override suspend fun signedAvatarUrl(path: String): String {
        signCalls++
        return "https://example.test/sign/$path?token=$signCalls"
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

    private val joined = MutableSharedFlow<Unit>(extraBufferCapacity = 4)

    override fun partnerJoined(userId: String): Flow<Unit> = joined

    fun emitPartnerJoined() {
        check(joined.tryEmit(Unit)) { "no collector or buffer full" }
    }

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

/** The test partner bot on the fake backend; [onCreate] / [onRemove] let a test change the couple the fakes return. */
class FakeDevPartnerDataSource : DevPartnerDataSource {
    var tester = true
    var exists = false
    var paired = false
    var real = false
    var pending: List<String> = emptyList()
    var error: Throwable? = null
    var onCreate: () -> Unit = {}
    var onRemove: () -> Unit = {}
    val calls = mutableListOf<String>()

    private fun check(call: String) {
        calls += call
        error?.let { throw it }
        if (!tester) throw FloveServerException("FORBIDDEN")
    }

    override suspend fun status(): DevPartnerStatus {
        check("status")
        return DevPartnerStatus(exists, paired, if (paired) pending else emptyList(), real)
    }

    override suspend fun create() {
        check("create")
        if (paired) throw FloveServerException("ALREADY_PAIRED")
        exists = true
        paired = true
        onCreate()
    }

    override suspend fun remove() {
        check("remove")
        if (!exists) throw FloveServerException("NOT_FOUND")
        exists = false
        paired = false
        real = false
        onRemove()
    }

    override suspend fun act(
        action: String,
        args: String,
    ): DevActionResult {
        check("act:$action")
        if (!paired) throw FloveServerException("NOT_FOUND")
        if (action != "ping") throw FloveServerException("INVALID:action")
        return DevActionResult(action, "ok")
    }

    override suspend fun doEverything(): List<DevActionResult> {
        check("doEverything")
        if (!paired) throw FloveServerException("NOT_FOUND")
        return pending.map { DevActionResult(it, "ok") }
    }
}
