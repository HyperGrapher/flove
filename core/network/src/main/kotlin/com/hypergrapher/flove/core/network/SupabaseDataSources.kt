package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.Answer
import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.DailySet
import com.hypergrapher.flove.core.model.DevActionResult
import com.hypergrapher.flove.core.model.DevPartnerStatus
import com.hypergrapher.flove.core.model.FeedCursor
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.HistoryDay
import com.hypergrapher.flove.core.model.Invite
import com.hypergrapher.flove.core.model.InvitePreview
import com.hypergrapher.flove.core.model.NotificationPrefs
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.Profile
import com.hypergrapher.flove.core.model.ProfilePatch
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.ThreadMessage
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
import io.github.jan.supabase.postgrest.result.PostgrestResult
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

private val SUBSCRIBE_TIMEOUT = 15.seconds

internal fun FloveSupabase.requireClient(): SupabaseClient = checkNotNull(client) { "Backend not configured" }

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
                        // L8: a session without a user id is not a sign-in yet
                        status.session.user
                            ?.id
                            ?.let { SessionState.SignedIn(it) } ?: SessionState.Unknown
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
            locale: String,
        ) {
            val user =
                supabase.requireClient().auth.signUpWith(Email) {
                    this.email = email
                    this.password = password
                    // read by the profile trigger (private.handle_new_user)
                    data = buildJsonObject { put("locale", locale) }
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

        override suspend fun account(): AccountInfo? {
            val auth = supabase.requireClient().auth
            val stored = auth.currentUserOrNull() ?: return null
            // a session that was refreshed may come without the identities
            val user = if (stored.identities == null) auth.retrieveUserForCurrentSession() else stored
            val google = user.identities?.firstOrNull { it.provider == "google" }
            return AccountInfo(
                email = user.email.orEmpty(),
                hasPassword = user.identities?.any { it.provider == "email" } == true,
                googleId =
                    google
                        ?.identityData
                        ?.get("sub")
                        ?.jsonPrimitive
                        ?.contentOrNull,
            )
        }

        override suspend fun signOut() {
            val auth = supabase.requireClient().auth
            try {
                auth.signOut()
            } catch (e: CancellationException) {
                throw e
            } catch (
                @Suppress("TooGenericExceptionCaught") _: Exception,
            ) {
                // Offline (or the server refused): the person still gets signed out on this phone (review M6).
                auth.clearSession()
            }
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
                        loveLanguage = patch.loveLanguage,
                        relationshipType = patch.relationshipType,
                        livingSituation = patch.livingSituation,
                    ),
                ) {
                    select()
                    filter { eq("id", userId) }
                }.decodeSingle<ProfileDto>()
                .toModel()

        override suspend fun setLocaleAndTimezone(
            locale: String,
            timezone: String,
        ) {
            supabase
                .requireClient()
                .postgrest
                .rpc(
                    "set_my_locale_and_timezone",
                    buildJsonObject {
                        put("locale", locale)
                        put("timezone", timezone)
                    },
                )
        }

        override suspend fun setOnboardingStep(step: Int): Int =
            supabase
                .requireClient()
                .postgrest
                .rpc("set_onboarding_step", buildJsonObject { put("step", step) })
                .decodeAs<Int>()

        override suspend fun setTogetherSince(day: LocalDate?) {
            supabase
                .requireClient()
                .postgrest
                .rpc("set_together_since", buildJsonObject { put("day", day?.toString()) })
        }
    }

@Singleton
class SupabasePairingDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : PairingDataSource {
        override suspend fun currentInvite(userId: String): Invite? =
            supabase
                .requireClient()
                .from("pair_invites")
                .select {
                    filter {
                        eq("created_by", userId)
                        exact("used_by", null)
                        gt("expires_at", Instant.now().toString())
                    }
                    order("created_at", Order.DESCENDING)
                    limit(1)
                }.decodeList<InviteDto>()
                .firstOrNull()
                ?.let { Invite(it.code, parseInstant(it.expiresAt)) }

        override suspend fun createInvite(): Invite {
            val dto =
                supabase
                    .requireClient()
                    .postgrest
                    .rpc("create_invite")
                    .decodeAs<InviteDto>()
            return Invite(dto.code, parseInstant(dto.expiresAt))
        }

        override suspend fun previewInvite(code: String): InvitePreview {
            val reply =
                supabase
                    .requireClient()
                    .postgrest
                    .rpc("preview_invite", buildJsonObject { put("code", code) })
                    .decodeAs<InviteReplyDto>()
            reply.error?.let { throw FloveServerException(it) }
            return InvitePreview(checkNotNull(reply.displayName), reply.avatarPath)
        }

        override suspend fun acceptInvite(code: String) {
            val reply =
                supabase
                    .requireClient()
                    .postgrest
                    .rpc("accept_invite", buildJsonObject { put("code", code) })
                    .decodeAs<InviteReplyDto>()
            reply.error?.let { throw FloveServerException(it) }
        }

        override suspend fun unpair() {
            supabase.requireClient().postgrest.rpc("unpair")
        }
    }

/** An error the server returned as data (a counted failed try), in the same `FLOVE:CODE` form as raised errors. */
class FloveServerException(
    code: String,
) : RuntimeException("FLOVE:$code")

@Singleton
class SupabaseStorageDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : StorageDataSource {
        override suspend fun uploadAvatar(
            path: String,
            bytes: ByteArray,
            overwrite: Boolean,
        ) {
            supabase
                .requireClient()
                .storage
                .from(AVATARS)
                .upload(path, bytes) { upsert = overwrite }
        }

        override suspend fun deleteAvatar(path: String) {
            supabase
                .requireClient()
                .storage
                .from(AVATARS)
                .delete(path)
        }

        override suspend fun signedAvatarUrl(path: String): String =
            supabase
                .requireClient()
                .storage
                .from(AVATARS)
                .createSignedUrl(path, SIGNED_URL_LIFETIME)

        override suspend fun uploadMemoryPhoto(
            path: String,
            bytes: ByteArray,
            overwrite: Boolean,
        ) {
            supabase
                .requireClient()
                .storage
                .from(COUPLE_MEDIA)
                .upload(path, bytes) { upsert = overwrite }
        }

        override suspend fun deleteMemoryPhotos(paths: List<String>) {
            if (paths.isEmpty()) return
            supabase
                .requireClient()
                .storage
                .from(COUPLE_MEDIA)
                .delete(paths)
        }

        override suspend fun deleteLetterPhotos(paths: List<String>) = deleteMemoryPhotos(paths)

        override suspend fun signedMemoryPhotoUrl(path: String): String =
            supabase
                .requireClient()
                .storage
                .from(COUPLE_MEDIA)
                .createSignedUrl(path, SIGNED_URL_LIFETIME)

        override suspend fun uploadLetterPhoto(
            path: String,
            bytes: ByteArray,
        ) {
            supabase
                .requireClient()
                .storage
                .from(COUPLE_MEDIA)
                .upload(path, bytes) { upsert = false }
        }

        override suspend fun signedLetterPhotoUrl(path: String): String =
            supabase
                .requireClient()
                .storage
                .from(COUPLE_MEDIA)
                .createSignedUrl(path, SIGNED_URL_LIFETIME)

        override suspend fun uploadHum(
            path: String,
            bytes: ByteArray,
        ) {
            audio().upload(path, bytes) {
                upsert = false
                contentType = ContentType.Audio.MP4
            }
        }

        override suspend fun deleteHums(paths: List<String>) {
            if (paths.isNotEmpty()) audio().delete(paths)
        }

        override suspend fun signedHumUrl(path: String): String = audio().createSignedUrl(path, SIGNED_URL_LIFETIME)

        private fun audio() = supabase.requireClient().storage.from(COUPLE_AUDIO)

        private companion object {
            const val AVATARS = "avatars"
            const val COUPLE_MEDIA = "couple-media"
            const val COUPLE_AUDIO = "couple-audio"
            val SIGNED_URL_LIFETIME = 1.hours
        }
    }

@Singleton
class SupabaseCoupleDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : CoupleDataSource {
        override suspend fun fetchMyCouple(): MyCouple? {
            val result =
                supabase
                    .requireClient()
                    .postgrest
                    .rpc("get_my_couple")
            return result.toMyCouple()
        }

        override suspend fun updateSettings(patch: CoupleSettingsPatch): MyCouple? =
            supabase
                .requireClient()
                .postgrest
                .rpc(
                    "update_couple_settings",
                    buildJsonObject {
                        put("p_day_start", patch.dayStart)
                        put("p_together_since", patch.togetherSince?.toString())
                        put("p_timezone", patch.timezone)
                    },
                ).toMyCouple()

        /** An unpaired user gets JSON null. */
        private fun PostgrestResult.toMyCouple(): MyCouple? {
            if (data.trim() == "null") return null
            val dto = decodeAs<MyCoupleDto>()
            if (dto.couple.status != "active") return null
            return MyCouple(CoupleSnapshot(dto.couple.toModel(), dto.partnerId), dto.partner?.toModel())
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
            before: FeedCursor?,
        ): List<FeedEvent> =
            supabase
                .requireClient()
                .postgrest
                .rpc(
                    "feed_page",
                    buildJsonObject {
                        put("page_size", limit)
                        if (before != null) {
                            put("before_ts", before.createdAt.toString())
                            put("before_id", before.id)
                        }
                    },
                ).decodeList<FeedEventDto>()
                .map { it.toModel() }

        override suspend fun markRead(ids: List<String>) {
            if (ids.isEmpty()) return
            supabase
                .requireClient()
                .postgrest
                .rpc(
                    "mark_feed_read",
                    buildJsonObject {
                        putJsonArray("p_ids") { ids.forEach { add(JsonPrimitive(it)) } }
                    },
                )
        }

        override suspend fun markAllRead() {
            supabase
                .requireClient()
                .postgrest
                .rpc("mark_all_feed_read", buildJsonObject {})
        }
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
                // Every time the channel is (re)joined, also after a silent rejoin, the app catches up (review M7).
                val statusJob =
                    launch {
                        channel.status.collect { status ->
                            if (status == RealtimeChannel.Status.SUBSCRIBED) trySend(RealtimeSignal.Subscribed)
                        }
                    }
                try {
                    withTimeout(SUBSCRIBE_TIMEOUT) { channel.subscribe(blockUntilSubscribed = true) }
                } catch (e: TimeoutCancellationException) {
                    // not a cancellation of this flow: a failed attempt, so the manager reconnects with backoff
                    throw java.io.IOException("Realtime subscribe timed out", e)
                }
                try {
                    awaitClose()
                } finally {
                    feedJob.cancel()
                    couplesJob.cancel()
                    statusJob.cancel()
                    withContext(NonCancellable) { runCatching { client.realtime.removeChannel(channel) } }
                }
            }
        }

        override fun partnerJoined(userId: String): Flow<Unit> {
            val client = supabase.client ?: return emptyFlow()
            return callbackFlow {
                val channel = client.channel("pairing-$userId")
                val inserts =
                    channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                        table = "couple_members"
                        filter("user_id", io.github.jan.supabase.postgrest.query.filter.FilterOperator.EQ, userId)
                    }
                val job = launch { inserts.collect { trySend(Unit) } }
                channel.subscribe(blockUntilSubscribed = true)
                try {
                    awaitClose()
                } finally {
                    job.cancel()
                    withContext(NonCancellable) { runCatching { client.realtime.removeChannel(channel) } }
                }
            }
        }
    }

@Singleton
class SupabaseDevPartnerDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : DevPartnerDataSource {
        private val postgrest get() = supabase.requireClient().postgrest

        override suspend fun status(): DevPartnerStatus {
            val dto = postgrest.rpc("dev_partner_status").decodeAs<DevPartnerStatusDto>()
            return DevPartnerStatus(dto.exists, dto.paired, dto.pending, dto.real)
        }

        override suspend fun create() {
            postgrest.rpc("dev_create_partner")
        }

        override suspend fun remove() {
            postgrest.rpc("dev_remove_partner")
        }

        override suspend fun act(
            action: String,
            args: String,
        ): DevActionResult {
            val body =
                buildJsonObject {
                    put("action", action)
                    put("args", Json.parseToJsonElement(args))
                }
            val dto = postgrest.rpc("dev_partner_act", body).decodeAs<DevActionDto>()
            return DevActionResult(dto.action, dto.result, dto.memoryId, dto.roundId, dto.path)
        }

        override suspend fun doEverything(): List<DevActionResult> =
            postgrest
                .rpc("dev_partner_do_everything")
                .decodeAs<DevEverythingDto>()
                .done
                .map { DevActionResult(it.action, it.result) }
    }

@Singleton
class SupabaseQuestionsDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : QuestionsDataSource {
        private val postgrest get() = supabase.requireClient().postgrest

        override suspend fun todaySet(): DailySet = postgrest.rpc("get_today_set").decodeAs<DailySetDto>().toModel()

        override suspend fun setOfItem(itemId: String): DailySet =
            postgrest
                .rpc(
                    "get_daily_set_of_item",
                    buildJsonObject { put("p_item", itemId) },
                ).decodeAs<DailySetDto>()
                .toModel()

        override suspend fun submitAnswer(
            setId: String,
            questionId: String,
            choice: Int?,
            text: String?,
        ) {
            val body =
                buildJsonObject {
                    put("set_id", setId)
                    put("question_id", questionId)
                    put("choice", choice)
                    put("text_value", text)
                }
            postgrest.rpc("submit_answer", body)
        }

        override suspend fun answers(
            setId: String,
            questionId: String,
        ): List<Answer> =
            postgrest
                .from("answers")
                .select {
                    filter {
                        eq("set_id", setId)
                        eq("question_id", questionId)
                    }
                }.decodeList<AnswerDto>()
                .map { it.toModel() }

        override suspend fun thread(itemId: String): List<ThreadMessage> =
            postgrest
                .from("thread_messages")
                .select {
                    filter {
                        eq("subject_type", "question")
                        eq("subject_id", itemId)
                    }
                    order("created_at", Order.ASCENDING)
                }.decodeList<ThreadMessageDto>()
                .map { it.toModel() }

        override suspend fun postMessage(
            itemId: String,
            authorId: String,
            body: String,
        ): ThreadMessage {
            val args =
                buildJsonObject {
                    put("subject_type", "question")
                    put("subject_id", itemId)
                    put("body", body)
                }
            val posted = postgrest.rpc("post_thread_message", args).decodeAs<PostedMessageDto>()
            return ThreadMessage(posted.id, itemId, authorId, body, parseInstant(posted.createdAt))
        }

        override suspend fun markRead(itemId: String) {
            val args =
                buildJsonObject {
                    put("subject_type", "question")
                    put("subject_id", itemId)
                }
            postgrest.rpc("mark_read", args)
        }

        override suspend fun history(
            beforeDay: LocalDate?,
            maxDays: Int,
        ): List<HistoryDay> {
            val args =
                buildJsonObject {
                    put("before_day", beforeDay?.toString())
                    put("max_sets", maxDays)
                }
            return postgrest
                .rpc("question_history", args)
                .decodeAs<List<HistoryDayDto>>()
                .map { it.toModel() }
        }
    }

@Singleton
class SupabasePremiumDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : PremiumDataSource {
        override suspend fun setTestPremium(enabled: Boolean): PremiumSource {
            val args = buildJsonObject { put("enabled", enabled) }
            val dto =
                supabase
                    .requireClient()
                    .postgrest
                    .rpc("set_test_premium", args)
                    .decodeAs<TestPremiumDto>()
            return when (dto.source) {
                "test" -> PremiumSource.Test
                "play" -> PremiumSource.Play
                else -> PremiumSource.None
            }
        }
    }

@Singleton
class SupabasePushDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : PushDataSource {
        private fun postgrest() = supabase.requireClient().postgrest

        override suspend fun registerToken(
            token: String,
            label: String,
        ) {
            postgrest().rpc(
                "register_push_token",
                buildJsonObject {
                    put("p_token", token)
                    put("p_label", label)
                },
            )
        }

        override suspend fun setTokenWidgets(
            token: String,
            on: Boolean,
        ) {
            postgrest().rpc(
                "set_push_token_widgets",
                buildJsonObject {
                    put("p_token", token)
                    put("p_on", on)
                },
            )
        }

        override suspend fun unregisterToken(token: String) {
            postgrest().rpc("unregister_push_token", buildJsonObject { put("p_token", token) })
        }

        override suspend fun fetchPrefs(): NotificationPrefs =
            postgrest().rpc("get_notification_prefs").decodeAs<NotificationPrefsDto>().toModel()

        override suspend fun savePrefs(prefs: NotificationPrefs) {
            postgrest().rpc(
                "set_notification_prefs",
                buildJsonObject {
                    put("p_types", JsonObject(prefs.types.mapValues { JsonPrimitive(it.value) }))
                    put("p_quiet_start", prefs.quietStart?.let(::JsonPrimitive) ?: JsonNull)
                    put("p_quiet_end", prefs.quietEnd?.let(::JsonPrimitive) ?: JsonNull)
                    put("p_ritual_reminder", prefs.ritualReminder?.let(::JsonPrimitive) ?: JsonNull)
                },
            )
        }

        override suspend fun sendTestPush(): Int = postgrest().rpc("send_test_push").decodeAs<TestPushDto>().devices

        override suspend fun registeredDevices(): Int =
            postgrest()
                .from("push_tokens")
                .select()
                .decodeList<PushTokenIdDto>()
                .size

        override suspend fun devNewDayNow(): Boolean =
            postgrest().rpc("dev_new_day_now").decodeAs<DevNewDayDto>().emitted
    }

private fun NotificationPrefsDto.toModel(): NotificationPrefs =
    NotificationPrefs(types, quietStart, quietEnd, ritualReminder)
