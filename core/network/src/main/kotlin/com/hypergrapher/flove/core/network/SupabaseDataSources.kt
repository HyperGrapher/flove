package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.Profile
import com.hypergrapher.flove.core.model.ProfilePatch
import com.hypergrapher.flove.core.model.SessionState
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private fun FloveSupabase.requireClient(): SupabaseClient = checkNotNull(client) { "Backend not configured" }

@Singleton
class SupabaseAuthDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : AuthDataSource {
        override val sessionState: Flow<SessionState> =
            supabase.client?.auth?.sessionStatus?.map { status ->
                when (status) {
                    is SessionStatus.Initializing -> {
                        SessionState.Unknown
                    }

                    is SessionStatus.Authenticated -> {
                        SessionState.SignedIn(status.session.user?.id ?: "")
                    }

                    is SessionStatus.NotAuthenticated -> {
                        SessionState.SignedOut
                    }

                    // A failed refresh (offline start) keeps the stored session: the user stays signed in.
                    is SessionStatus.RefreshFailure -> {
                        supabase.client.auth
                            .currentSessionOrNull()
                            ?.user
                            ?.id
                            ?.let(SessionState::SignedIn)
                            ?: SessionState.SignedOut
                    }
                }
            } ?: flowOf(SessionState.SignedOut)

        override suspend fun signUpWithEmail(
            email: String,
            password: String,
        ) {
            val user =
                supabase.requireClient().auth.signUpWith(Email) {
                    this.email = email
                    this.password = password
                }
            // A confirmed email signs up "successfully" without identities (so accounts cannot be discovered).
            if (user != null && user.identities?.isEmpty() == true) throw EmailAlreadyRegisteredException()
        }

        override suspend fun signInWithEmail(
            email: String,
            password: String,
        ) {
            supabase.requireClient().auth.signInWith(Email) {
                this.email = email
                this.password = password
            }
        }

        override suspend fun verifyEmailCode(
            email: String,
            code: String,
            purpose: EmailCodePurpose,
        ) {
            supabase.requireClient().auth.verifyEmailOtp(
                type = if (purpose == EmailCodePurpose.SignUp) OtpType.Email.SIGNUP else OtpType.Email.RECOVERY,
                email = email,
                token = code,
            )
        }

        override suspend fun resendSignUpCode(email: String) {
            supabase.requireClient().auth.resendEmail(OtpType.Email.SIGNUP, email)
        }

        override suspend fun sendPasswordResetCode(email: String) {
            supabase.requireClient().auth.resetPasswordForEmail(email)
        }

        override suspend fun updatePassword(newPassword: String) {
            supabase.requireClient().auth.updateUser { password = newPassword }
        }

        override suspend fun signInWithGoogle(
            idToken: String,
            rawNonce: String,
        ) {
            supabase.requireClient().auth.signInWith(IDToken) {
                this.idToken = idToken
                provider = Google
                nonce = rawNonce
            }
        }

        override suspend fun signOut() {
            supabase.requireClient().auth.signOut()
        }
    }

@Singleton
class SupabaseProfileDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : ProfileDataSource {
        override suspend fun fetchProfile(userId: String): Profile? =
            supabase
                .requireClient()
                .from("profiles")
                .select { filter { eq("id", userId) } }
                .decodeSingleOrNull<ProfileDto>()
                ?.toModel()

        override suspend fun updateProfile(
            userId: String,
            patch: ProfilePatch,
        ): Profile =
            supabase
                .requireClient()
                .from("profiles")
                .update(
                    ProfilePatchDto(
                        displayName = patch.displayName,
                        avatarPath = patch.avatarPath,
                        birthday = patch.birthday?.toString(),
                        locale = patch.locale,
                        timezone = patch.timezone,
                        loveLanguage = patch.loveLanguage,
                        relationshipType = patch.relationshipType,
                        livingSituation = patch.livingSituation,
                        onboardingStep = patch.onboardingStep,
                    ),
                ) {
                    select()
                    filter { eq("id", userId) }
                }.decodeSingle<ProfileDto>()
                .toModel()
    }

@Singleton
class SupabaseCoupleDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : CoupleDataSource {
        override suspend fun fetchMyCouple(userId: String): CoupleSnapshot? {
            val client = supabase.requireClient()
            val mine =
                client
                    .from("couple_members")
                    .select {
                        filter {
                            eq("user_id", userId)
                            exact("left_at", null)
                        }
                    }.decodeSingleOrNull<MemberDto>() ?: return null
            val couple =
                client
                    .from("couples")
                    .select { filter { eq("id", mine.coupleId) } }
                    .decodeSingleOrNull<CoupleDto>()
                    ?.takeIf { it.status == "active" } ?: return null
            val partner =
                client
                    .from("couple_members")
                    .select {
                        filter {
                            eq("couple_id", mine.coupleId)
                            neq("user_id", userId)
                            exact("left_at", null)
                        }
                    }.decodeSingleOrNull<MemberDto>()
            return CoupleSnapshot(couple.toModel(), partner?.userId)
        }

        override suspend fun coupleToday(coupleId: String): LocalDate =
            LocalDate.parse(
                supabase
                    .requireClient()
                    .postgrest
                    .rpc("couple_today", buildJsonObject { put("couple", coupleId) })
                    .decodeAs<String>(),
            )

        override suspend fun nextDayStart(coupleId: String): Instant =
            parseInstant(
                supabase
                    .requireClient()
                    .postgrest
                    .rpc("couple_next_day_start", buildJsonObject { put("couple", coupleId) })
                    .decodeAs<String>(),
            )
    }

@Singleton
class SupabaseFeedDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : FeedDataSource {
        override suspend fun fetchEvents(
            coupleId: String,
            limit: Int,
            before: Instant?,
        ): List<FeedEvent> =
            supabase
                .requireClient()
                .from("feed_events")
                .select {
                    filter {
                        eq("couple_id", coupleId)
                        if (before != null) lt("created_at", before.toString())
                    }
                    order("created_at", Order.DESCENDING)
                    limit(limit.toLong())
                }.decodeList<FeedEventDto>()
                .map { it.toModel() }
    }

@Singleton
class SupabaseRealtimeDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : RealtimeDataSource {
        override fun coupleSignals(coupleId: String): Flow<RealtimeSignal> {
            val client = supabase.client ?: return emptyFlow()
            return callbackFlow {
                val channel = client.channel("couple-$coupleId")
                val feed =
                    channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                        table = "feed_events"
                        filter("couple_id", io.github.jan.supabase.postgrest.query.filter.FilterOperator.EQ, coupleId)
                    }
                val couples =
                    channel.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
                        table = "couples"
                        filter("id", io.github.jan.supabase.postgrest.query.filter.FilterOperator.EQ, coupleId)
                    }
                val feedJob =
                    launch {
                        feed.collect { action ->
                            val type = (action.record["type"] as? JsonPrimitive)?.contentOrNull
                            trySend(RealtimeSignal.FeedEventInserted(type))
                        }
                    }
                val couplesJob = launch { couples.collect { trySend(RealtimeSignal.CoupleChanged) } }
                channel.subscribe(blockUntilSubscribed = true)
                try {
                    awaitClose()
                } finally {
                    feedJob.cancel()
                    couplesJob.cancel()
                    withContext(NonCancellable) { runCatching { client.realtime.removeChannel(channel) } }
                }
            }
        }
    }
