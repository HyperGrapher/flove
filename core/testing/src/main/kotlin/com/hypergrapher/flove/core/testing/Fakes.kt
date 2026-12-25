package com.hypergrapher.flove.core.testing

import android.content.Context
import androidx.room.Room
import com.hypergrapher.flove.core.data.AppLanguage
import com.hypergrapher.flove.core.data.AppLanguages
import com.hypergrapher.flove.core.data.EncodedPhoto
import com.hypergrapher.flove.core.data.MemoryFileCleanup
import com.hypergrapher.flove.core.data.MemoryUploadProgress
import com.hypergrapher.flove.core.data.MemoryUploadQueue
import com.hypergrapher.flove.core.data.PhotoEncoder
import com.hypergrapher.flove.core.database.FloveDatabase
import com.hypergrapher.flove.core.model.Answer
import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.DailyItem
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
import com.hypergrapher.flove.core.model.QuestionKind
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.feed.CoupleDay
import com.hypergrapher.flove.core.model.feed.PendingDayRule
import com.hypergrapher.flove.core.model.letters.FREE_SEALED_LETTER_LIMIT
import com.hypergrapher.flove.core.model.letters.Letter
import com.hypergrapher.flove.core.model.letters.LetterBody
import com.hypergrapher.flove.core.model.letters.LetterOccasion
import com.hypergrapher.flove.core.model.letters.LetterStatus
import com.hypergrapher.flove.core.model.letters.LetterTrigger
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.MemoryPhoto
import com.hypergrapher.flove.core.model.memories.MemorySide
import com.hypergrapher.flove.core.model.memories.OnThisDayMemory
import com.hypergrapher.flove.core.model.music.SongPick
import com.hypergrapher.flove.core.model.rituals.Feeling
import com.hypergrapher.flove.core.model.rituals.FeelingsState
import com.hypergrapher.flove.core.model.rituals.MyRating
import com.hypergrapher.flove.core.model.rituals.NudgeResult
import com.hypergrapher.flove.core.model.rituals.OwnDayRating
import com.hypergrapher.flove.core.model.rituals.TonightState
import com.hypergrapher.flove.core.network.AccountDataSource
import com.hypergrapher.flove.core.network.AccountInfo
import com.hypergrapher.flove.core.network.AuthDataSource
import com.hypergrapher.flove.core.network.CoupleDataSource
import com.hypergrapher.flove.core.network.CoupleSettingsPatch
import com.hypergrapher.flove.core.network.DevPartnerDataSource
import com.hypergrapher.flove.core.network.EmailCodePurpose
import com.hypergrapher.flove.core.network.FeedDataSource
import com.hypergrapher.flove.core.network.FloveServerException
import com.hypergrapher.flove.core.network.LettersDataSource
import com.hypergrapher.flove.core.network.MemoriesDataSource
import com.hypergrapher.flove.core.network.MyCouple
import com.hypergrapher.flove.core.network.PairingDataSource
import com.hypergrapher.flove.core.network.PremiumDataSource
import com.hypergrapher.flove.core.network.ProfileDataSource
import com.hypergrapher.flove.core.network.PushDataSource
import com.hypergrapher.flove.core.network.QuestionsDataSource
import com.hypergrapher.flove.core.network.RealtimeDataSource
import com.hypergrapher.flove.core.network.RealtimeSignal
import com.hypergrapher.flove.core.network.RitualsDataSource
import com.hypergrapher.flove.core.network.StorageDataSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import java.io.File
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
        locale: String,
    ) = record("signUp:$email:$locale")

    override suspend fun signInWithEmail(
        email: String,
        password: String,
    ) {
        record("signIn:$email")
        state.value = SessionState.SignedIn(signsInAs)
    }

    override suspend fun verifyEmailCode(
        email: String,
        code: String,
        purpose: EmailCodePurpose,
    ) {
        record("verify:$email:$code:$purpose")
        state.value = SessionState.SignedIn(signsInAs)
    }

    override suspend fun resendSignUpCode(email: String) = record("resend:$email")

    override suspend fun sendPasswordResetCode(email: String) = record("reset:$email")

    override suspend fun updatePassword(newPassword: String) = record("updatePassword")

    override suspend fun signInWithGoogle(
        idToken: String,
        rawNonce: String,
    ) {
        record("google:$idToken:$rawNonce")
        state.value = SessionState.SignedIn(signsInAs)
    }

    var accountInfo: AccountInfo? = AccountInfo("ada@example.test", hasPassword = true, googleId = null)

    /** Who a sign-in gives; set it to the current user for a second sign-in. */
    var signsInAs = "user-1"

    override suspend fun account(): AccountInfo? = accountInfo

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
                avatarPath = patch.avatarPath ?: current.avatarPath,
            )
        profiles[userId] = updated
        return updated
    }

    val localeCalls = mutableListOf<Pair<String, String>>()

    override suspend fun setLocaleAndTimezone(
        locale: String,
        timezone: String,
    ) {
        error?.let { throw it }
        localeCalls += locale to timezone
        profiles[me]?.let { profiles[me] = it.copy(locale = locale, timezone = timezone) }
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

    /** The next photo arrives, but the answer is lost on the way back. */
    var loseNextAnswer = false

    private fun answer() {
        if (loseNextAnswer) {
            loseNextAnswer = false
            throw java.io.IOException("answer lost")
        }
    }

    /** As the server does: a file that is there is only replaced when the upload says so. */
    private fun refuseExisting(
        path: String,
        overwrite: Boolean,
    ) = check(overwrite || path !in uploaded) { "Duplicate: $path" }

    override suspend fun uploadAvatar(
        path: String,
        bytes: ByteArray,
        overwrite: Boolean,
    ) {
        uploadError?.let { throw it }
        refuseExisting(path, overwrite)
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

    override suspend fun uploadMemoryPhoto(
        path: String,
        bytes: ByteArray,
        overwrite: Boolean,
    ) {
        uploadError?.let { throw it }
        refuseExisting(path, overwrite)
        uploaded[path] = bytes
        answer()
    }

    override suspend fun uploadLetterPhoto(
        path: String,
        bytes: ByteArray,
    ) {
        uploadError?.let { throw it }
        uploaded[path] = bytes
    }

    override suspend fun signedLetterPhotoUrl(path: String): String = "https://example.test/letter/$path"

    override suspend fun uploadHum(
        path: String,
        bytes: ByteArray,
    ) {
        uploadError?.let { throw it }
        refuseExisting(path, overwrite = false)
        uploaded[path] = bytes
        answer()
    }

    override suspend fun deleteHums(paths: List<String>) = deleteMemoryPhotos(paths)

    override suspend fun signedHumUrl(path: String): String =
        if (path in uploaded) "https://example.test/hum/$path" else error("not found")

    override suspend fun deleteMemoryPhotos(paths: List<String>) {
        deleted += paths
        paths.forEach { uploaded.remove(it) }
    }

    override suspend fun deleteLetterPhotos(paths: List<String>) = deleteMemoryPhotos(paths)

    /** Paths that have no object: signing them fails, as it does on the server. */
    val missing = mutableSetOf<String>()

    override suspend fun signedMemoryPhotoUrl(path: String): String {
        signCalls++
        if (path in missing) throw FloveServerException("NOT_FOUND")
        return "https://example.test/sign/$path?token=$signCalls"
    }
}

/** Records the storage deletes that were handed to the background instead of done at once. */
class FakeMemoryFileCleanup : MemoryFileCleanup {
    val scheduled = mutableListOf<List<String>>()

    override fun schedule(paths: List<String>) {
        scheduled += listOf(paths)
    }
}

/** The upload queue without WorkManager: records what was queued and lets a test say what is running. */
class FakeMemoryUploadQueue : MemoryUploadQueue {
    data class Queued(
        val memoryId: String,
        val coupleId: String,
        val behindRunning: Boolean,
    )

    val queued = mutableListOf<Queued>()
    val running = MutableStateFlow<Map<String, MemoryUploadProgress>>(emptyMap())
    var cancelAllCalls = 0

    override fun enqueue(
        memoryId: String,
        coupleId: String,
        behindRunning: Boolean,
    ) {
        queued += Queued(memoryId, coupleId, behindRunning)
    }

    override fun progress(memoryId: String): Flow<MemoryUploadProgress?> = running.map { it[memoryId] }

    override fun cancelAll() {
        cancelAllCalls++
    }
}

/** An in-memory couple's memories: the functions' answers without the database. */
class FakeMemoriesDataSource(
    private val me: String = "me",
) : MemoriesDataSource {
    val memories = mutableListOf<Memory>()
    var onThisDay: List<OnThisDayMemory> = emptyList()
    var error: Throwable? = null

    /** Fails only `addPhoto`, e.g. with the photo limit. */
    var addPhotoError: Throwable? = null

    /** How often `list` ran, and how long (virtual ms) each run takes, so tests can overlap refreshes. */
    var listCalls = 0

    /** The song of each `create` and `update`, in order. */
    val songPicks = mutableListOf<SongPick?>()

    /** The day each `create` was given (null = the server decides). */
    val createdOn = mutableListOf<LocalDate?>()
    var listDelayMs = 0L
    private var counter = 0
    private val now: Instant = Instant.parse("2026-12-20T10:00:00Z")

    private fun failIfSet() {
        error?.let { throw it }
    }

    private fun find(id: String): Memory = memories.first { it.id == id }

    override suspend fun list(): List<Memory> {
        listCalls++
        if (listDelayMs > 0) kotlinx.coroutines.delay(listDelayMs)
        failIfSet()
        return memories.sortedWith(compareByDescending<Memory> { it.happenedOn }.thenByDescending { it.createdAt })
    }

    override suspend fun create(
        title: String,
        happenedOn: LocalDate?,
        placeName: String?,
        side: String?,
        position: GeoPoint?,
        song: SongPick?,
    ): String {
        failIfSet()
        songPicks += song
        createdOn += happenedOn
        val id = "memory-${++counter}"
        memories +=
            Memory(
                id = id,
                title = title,
                happenedOn = happenedOn ?: FAKE_TODAY,
                placeName = placeName,
                createdBy = me,
                coverPhotoId = null,
                photos = emptyList(),
                sides = side?.let { listOf(MemorySide(id, me, it, now)) } ?: emptyList(),
                createdAt = now,
                updatedAt = now,
                position = position,
                songId = songIdOf(song, null),
            )
        return id
    }

    override suspend fun update(
        memoryId: String,
        title: String,
        happenedOn: LocalDate,
        placeName: String?,
        position: GeoPoint?,
        song: SongPick?,
    ) {
        failIfSet()
        songPicks += song
        val index = memories.indexOfFirst { it.id == memoryId }
        memories[index] =
            memories[index].copy(
                title = title,
                happenedOn = happenedOn,
                placeName = placeName,
                position = position,
                songId = songIdOf(song, memories[index].songId),
            )
    }

    override suspend fun setSide(
        memoryId: String,
        body: String,
    ) {
        failIfSet()
        val index = memories.indexOfFirst { it.id == memoryId }
        val others = memories[index].sides.filterNot { it.userId == me }
        memories[index] = memories[index].copy(sides = others + MemorySide(memoryId, me, body, now))
    }

    /** Memories whose side was asked for, in order. */
    val asked = mutableListOf<String>()

    override suspend fun askForSide(memoryId: String) {
        failIfSet()
        asked += memoryId
    }

    override suspend fun addPhoto(
        memoryId: String,
        path: String,
        width: Int,
        height: Int,
    ): String {
        failIfSet()
        addPhotoError?.let { throw it }
        val memory = find(memoryId)
        val existing = memory.photos.firstOrNull { it.path == path }
        if (existing != null) return existing.id
        val photo = MemoryPhoto(id = "photo-${++counter}", memoryId, path, width, height, memory.photos.size)
        val index = memories.indexOf(memory)
        memories[index] = memory.copy(photos = memory.photos + photo, coverPhotoId = memory.coverPhotoId ?: photo.id)
        return photo.id
    }

    override suspend fun removePhoto(photoId: String): String {
        failIfSet()
        val memory = memories.first { m -> m.photos.any { it.id == photoId } }
        val photo = memory.photos.first { it.id == photoId }
        val index = memories.indexOf(memory)
        memories[index] = memory.copy(photos = memory.photos - photo)
        return photo.path
    }

    override suspend fun delete(memoryId: String): List<String> {
        failIfSet()
        val memory = find(memoryId)
        memories.remove(memory)
        return memory.photos.map { it.path }
    }

    override suspend fun onThisDay(): List<OnThisDayMemory> {
        failIfSet()
        return onThisDay
    }
}

class FakeCoupleDataSource : CoupleDataSource {
    var snapshot: CoupleSnapshot? = null
    var today: LocalDate = LocalDate.of(2026, 12, 16)
    var nextStart: Instant = Instant.parse("2026-12-16T23:00:00Z")
    var error: Throwable? = null
    var fetchCalls = 0

    /** The partner profile `get_my_couple` returns; null makes the app fetch it separately. */
    var partner: Profile? = null

    override suspend fun fetchMyCouple(): MyCouple? {
        fetchCalls++
        error?.let { throw it }
        return snapshot?.let { MyCouple(it, partner) }
    }

    override suspend fun coupleToday(coupleId: String): LocalDate = error?.let { throw it } ?: today

    override suspend fun nextDayStart(coupleId: String): Instant = error?.let { throw it } ?: nextStart

    val settingsCalls = mutableListOf<CoupleSettingsPatch>()

    /** Changes the start date at once; a day rule waits, as on the server. */
    override suspend fun updateSettings(patch: CoupleSettingsPatch): MyCouple? {
        error?.let { throw it }
        settingsCalls += patch
        snapshot =
            snapshot?.let {
                val couple = it.couple
                val zone = CoupleDay.zoneOf(patch.timezone ?: couple.timezone)
                val changesRule = patch.dayStart != null || patch.timezone != null
                it.copy(
                    couple =
                        couple.copy(
                            togetherSince = patch.togetherSince ?: couple.togetherSince,
                            pending =
                                if (changesRule) {
                                    PendingDayRule(zone, patch.dayStart ?: couple.dayStart, nextStart, today)
                                } else {
                                    couple.pending
                                },
                        ),
                )
            }
        return fetchMyCouple()
    }
}

class FakeAccountDataSource : AccountDataSource {
    var error: Throwable? = null
    var file: ByteArray = "{}".toByteArray()
    val calls = mutableListOf<String>()

    private fun record(call: String) {
        calls += call
        error?.let { throw it }
    }

    override suspend fun requestExport(): String {
        record("export")
        return "https://example.test/export.json"
    }

    override suspend fun download(url: String): ByteArray = file.also { record("download:$url") }

    override suspend fun deleteAccount() = record("delete")
}

class FakeAppLanguages(
    override var chosen: AppLanguage = AppLanguage.System,
) : AppLanguages {
    override val spoken: String get() = chosen.tag ?: "en"

    override fun choose(language: AppLanguage) {
        chosen = language
    }
}

class FakeFeedDataSource : FeedDataSource {
    var events: List<FeedEvent> = emptyList()
    var error: Throwable? = null
    var fetchCalls = 0
    val markedRead = mutableListOf<String>()
    val markReadBatches = mutableListOf<List<String>>()
    var markedAllRead = 0

    override suspend fun markRead(ids: List<String>) {
        error?.let { throw it }
        markedRead += ids
        markReadBatches += ids
    }

    override suspend fun markAllRead() {
        error?.let { throw it }
        markedAllRead++
    }

    override suspend fun fetchEvents(
        coupleId: String,
        limit: Int,
        before: FeedCursor?,
    ): List<FeedEvent> {
        fetchCalls++
        error?.let { throw it }
        val sorted =
            events
                .filter { it.coupleId == coupleId }
                .sortedWith(compareByDescending<FeedEvent> { it.createdAt }.thenByDescending { it.id })
        val older =
            if (before == null) {
                sorted
            } else {
                sorted.filter { e ->
                    e.createdAt < before.createdAt || (e.createdAt == before.createdAt && e.id < before.id)
                }
            }
        return older.take(limit)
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
            emit(RealtimeSignal.Subscribed)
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
        return when (action) {
            "ping", "add_memory_photo", "react_memory" -> {
                DevActionResult(action, "ok")
            }

            "hum_draft" -> {
                DevActionResult(action, "ok", roundId = "bot-hum", path = "couple1/hums/bot-hum.m4a")
            }

            "hum_send" -> {
                DevActionResult(action, "ok")
            }

            "add_memory" -> {
                memoriesMade += 1
                DevActionResult(action, "ok", memoryId = "bot-memory-$memoriesMade")
            }

            else -> {
                throw FloveServerException("INVALID:action")
            }
        }
    }

    /** How many memories the bot added through `add_memory`; each gets an id `bot-memory-N`. */
    var memoriesMade = 0

    override suspend fun doEverything(): List<DevActionResult> {
        check("doEverything")
        if (!paired) throw FloveServerException("NOT_FOUND")
        return pending.map { DevActionResult(it, "ok") }
    }
}

/** Four questions, one of each kind, as the server would hand them out. */
@Suppress("MagicNumber") // sample data
fun sampleDailySet(
    id: String = "set1",
    day: LocalDate = LocalDate.of(2026, 12, 18),
    nextDayStart: java.time.Instant = java.time.Instant.parse("2026-12-18T23:00:00Z"),
): DailySet {
    fun item(
        position: Int,
        kind: QuestionKind,
        prompt: String,
        options: List<String> = emptyList(),
    ) = DailyItem(
        "item$position",
        id,
        position,
        "q$position",
        "key$position",
        kind,
        prompt,
        options,
        mine = false,
        theirs = false,
    )
    return DailySet(
        id,
        day,
        nextDayStart,
        listOf(
            item(1, QuestionKind.Guess, "What would {partner} pick?", listOf("Tea", "Coffee", "Juice")),
            item(2, QuestionKind.PickOne, "Pick a trip", listOf("Beach", "City", "Hiking")),
            item(3, QuestionKind.YesNo, "Do you like surprises?"),
            item(4, QuestionKind.Write, "What made you smile today?"),
        ),
    )
}

/**
 * The questions backend in memory, with the reveal rule: the partner's answers are only returned once I answered the
 * same question. Tests drive the partner through [partnerAnswers] and [partnerMessages].
 */
class FakeQuestionsDataSource(
    private val me: String = "me",
    private val partner: String = "partner",
) : QuestionsDataSource {
    var set: DailySet = sampleDailySet()
    val partnerAnswers = mutableMapOf<String, Answer>()
    private val myAnswers = mutableMapOf<String, Answer>()
    val messages = mutableListOf<ThreadMessage>()
    var error: Throwable? = null
    var submitError: Throwable? = null
    val calls: MutableList<String> = java.util.concurrent.CopyOnWriteArrayList()

    private fun check(call: String) {
        calls += call
        error?.let { throw it }
    }

    override suspend fun todaySet(): DailySet {
        check("todaySet")
        return set.copy(
            items =
                set.items.map {
                    it.copy(
                        mine = it.questionId in myAnswers,
                        theirs = it.questionId in partnerAnswers,
                    )
                },
        )
    }

    /** Past sets the server still knows, by [setOfItem]. */
    val olderSets = mutableListOf<DailySet>()

    override suspend fun setOfItem(itemId: String): DailySet {
        check("setOfItem:$itemId")
        return (listOf(set) + olderSets).firstOrNull { s -> s.items.any { it.itemId == itemId } }
            ?: throw FloveServerException("NOT_FOUND")
    }

    override suspend fun submitAnswer(
        setId: String,
        questionId: String,
        choice: Int?,
        text: String?,
    ) {
        check("submit:$questionId")
        submitError?.let { throw it }
        myAnswers[questionId] = Answer(setId, questionId, me, choice, text)
    }

    override suspend fun answers(
        setId: String,
        questionId: String,
    ): List<Answer> {
        check("answers:$questionId")
        val mine = myAnswers[questionId] ?: return emptyList()
        return listOfNotNull(mine, partnerAnswers[questionId])
    }

    override suspend fun thread(itemId: String): List<ThreadMessage> {
        check("thread:$itemId")
        val item = set.items.first { it.itemId == itemId }
        if (item.questionId !in myAnswers) return emptyList()
        return messages.filter { it.subjectId == itemId }
    }

    override suspend fun postMessage(
        itemId: String,
        authorId: String,
        body: String,
    ): ThreadMessage {
        check("post:$itemId")
        return ThreadMessage(
            "m${messages.size + 1}",
            itemId,
            authorId,
            body,
            java.time.Instant
                .parse("2026-12-18T10:00:00Z")
                .plusSeconds(messages.size.toLong()),
        ).also { messages += it }
    }

    override suspend fun markRead(itemId: String) {
        check("markRead:$itemId")
    }

    /** What `question_history` returns for a premium couple; a free couple gets `PREMIUM_REQUIRED`. */
    var historyDays: List<HistoryDay> = emptyList()
    var premium: Boolean = true

    override suspend fun history(
        beforeDay: LocalDate?,
        maxDays: Int,
    ): List<HistoryDay> {
        check("history:${beforeDay ?: "latest"}")
        if (!premium) throw FloveServerException("PREMIUM_REQUIRED")
        return historyDays.filter { beforeDay == null || it.day < beforeDay }.sortedByDescending { it.day }.take(
            maxDays,
        )
    }

    /** What the partner does: answer a question (index for choice kinds, text for write). */
    fun partnerAnswers(
        questionId: String,
        choice: Int? = null,
        text: String? = null,
    ) {
        partnerAnswers[questionId] = Answer(set.id, questionId, partner, choice, text)
    }
}

/** The entitlement actions in memory: a tester can switch test premium, anybody else gets `FORBIDDEN`. */
class FakePremiumDataSource : PremiumDataSource {
    var tester = true
    var source = PremiumSource.None
    var error: Throwable? = null
    val calls = mutableListOf<Boolean>()

    override suspend fun setTestPremium(enabled: Boolean): PremiumSource {
        calls += enabled
        error?.let { throw it }
        if (!tester) throw FloveServerException("FORBIDDEN")
        if (source != PremiumSource.Play) source = if (enabled) PremiumSource.Test else PremiumSource.None
        return source
    }
}

/** Device tokens and preferences in memory; [nextError] is thrown by the next call (then cleared). */
class FakePushDataSource : PushDataSource {
    /** Token to device label, for the devices registered to the signed-in account. */
    val registered = mutableMapOf<String, String>()
    var prefs = NotificationPrefs()
    var devices = 1
    var nextError: Throwable? = null

    /** Every call, as "name:args", so tests can assert what was sent. */
    val calls = mutableListOf<String>()

    private fun step(name: String) {
        calls += name
        nextError?.let {
            nextError = null
            throw it
        }
    }

    override suspend fun registerToken(
        token: String,
        label: String,
    ) {
        step("register:$token")
        registered[token] = label
    }

    /** The `widgets` flag of each token, as last set. */
    val widgetFlags = mutableMapOf<String, Boolean>()

    override suspend fun setTokenWidgets(
        token: String,
        on: Boolean,
    ) {
        step("widgets:$token:$on")
        widgetFlags[token] = on
    }

    override suspend fun unregisterToken(token: String) {
        step("unregister:$token")
        registered.remove(token)
    }

    override suspend fun fetchPrefs(): NotificationPrefs {
        step("prefs")
        return prefs
    }

    override suspend fun savePrefs(prefs: NotificationPrefs) {
        step("savePrefs")
        this.prefs = prefs
    }

    override suspend fun sendTestPush(): Int {
        step("testPush")
        return devices
    }

    /** Reads do not record a call, so the call list stays the list of sends. */
    override suspend fun registeredDevices(): Int = registered.size

    /** What `dev_new_day_now` answers: false once today's push went out. */
    var newDayEmits = true

    override suspend fun devNewDayNow(): Boolean {
        step("devNewDay")
        return newDayEmits
    }
}

/** The streak and the couple's counts, as set by a test. */
class FakeStreakDataSource(
    var streak: com.hypergrapher.flove.core.model.streak.StreakState = emptyStreak(),
    var counts: com.hypergrapher.flove.core.model.streak.CoupleStats =
        com.hypergrapher.flove.core.model.streak
            .CoupleStats(0, 0, 0, 0, 0),
) : com.hypergrapher.flove.core.network.StreakDataSource {
    var failWith: Throwable? = null
    var calls = 0

    override suspend fun state(): com.hypergrapher.flove.core.model.streak.StreakState {
        calls++
        failWith?.let { throw it }
        return streak
    }

    override suspend fun stats(): com.hypergrapher.flove.core.model.streak.CoupleStats {
        failWith?.let { throw it }
        return counts
    }

    companion object {
        fun emptyStreak(day: LocalDate = LocalDate.parse("2026-12-18")) =
            com.hypergrapher.flove.core.model.streak.StreakState(
                current = 0,
                longest = 0,
                freezesLeft = 1,
                freezesMax = 1,
                days = emptyList(),
                today =
                    com.hypergrapher.flove.core.model.streak.StreakToday(
                        day = day,
                        meDone = false,
                        partnerDone = false,
                        done = false,
                    ),
            )
    }
}

/** M09: a fake `tonight_state` source. Set [state] and [failWith] to script what the server answers. */
class FakeRitualsDataSource(
    var state: TonightState = TonightState(LocalDate.parse("2026-12-18"), null, false, null, null),
) : RitualsDataSource {
    var failWith: Throwable? = null
    var nudgeAnswer: NudgeResult = NudgeResult(sentToday = 1, limit = 20)
    var nudgesToday: Int = 0
    val ratingsByDay = mutableMapOf<LocalDate, OwnDayRating>()
    val rated = mutableListOf<Pair<Int, String?>>()
    var feelingsNow = FeelingsState()
    var feelingsCalls = 0
    var asks = 0
    var shareAt: java.time.Instant = java.time.Instant.parse("2026-12-18T12:00:00Z")
    val moods = mutableListOf<String>()
    var nudges = 0
    var tonightCalls = 0
    var jarNotes: List<com.hypergrapher.flove.core.model.rituals.Appreciation> = emptyList()

    override suspend fun appreciations(limit: Int): List<com.hypergrapher.flove.core.model.rituals.Appreciation> {
        failWith?.let { throw it }
        return jarNotes.take(limit)
    }

    override suspend fun tonight(): TonightState {
        tonightCalls++
        failWith?.let { throw it }
        return state
    }

    override suspend fun rateDay(
        rating: Int,
        line: String?,
    ): TonightState {
        failWith?.let { throw it }
        rated += rating to line
        state = state.copy(myRating = MyRating(rating, line))
        return state
    }

    override suspend fun feelings(): FeelingsState {
        feelingsCalls++
        failWith?.let { throw it }
        return feelingsNow
    }

    override suspend fun clearMood(): FeelingsState {
        failWith?.let { throw it }
        feelingsNow = feelingsNow.copy(mine = null)
        return feelingsNow
    }

    override suspend fun askFeeling() {
        failWith?.let { throw it }
        asks++
    }

    override suspend fun setMood(
        mood: String,
        note: String?,
    ) {
        failWith?.let { throw it }
        moods += mood
        feelingsNow = feelingsNow.copy(mine = Feeling(mood, shareAt, shareAt.plusSeconds(TWELVE_HOURS_SECONDS)))
    }

    override suspend fun sendAppreciation(body: String) {
        failWith?.let { throw it }
    }

    val hearted = mutableListOf<String>()

    override suspend fun heartAppreciation(id: String): Boolean {
        failWith?.let { throw it }
        hearted += id
        return true
    }

    override suspend fun sendNudge(): NudgeResult {
        failWith?.let { throw it }
        nudges++
        return nudgeAnswer
    }

    override suspend fun nudgesSentToday(
        userId: String,
        day: LocalDate,
    ): Int = nudgesToday

    override suspend fun myRatings(
        userId: String,
        from: LocalDate,
    ): List<OwnDayRating> {
        failWith?.let { throw it }
        return ratingsByDay.values.filter { !it.day.isBefore(from) }
    }
}

private const val TWELVE_HOURS_SECONDS = 12L * 3600

/** The fakes' "today": the date the memory fixtures are built around. */
private val FAKE_TODAY: LocalDate = LocalDate.of(2026, 12, 20)

/**
 * Letters in memory, with the server's rules that matter to the screens: drafts are the sender's alone, a body is
 * the sender's, or the receiver's once delivered, a free couple keeps [sealedLimit] letters waiting, and an anytime
 * letter is delivered at once. Tests set [letters] or [bodies] directly when they need another state.
 */
class FakeLettersDataSource(
    private val me: String = "me",
    private val partner: String = "partner",
) : LettersDataSource {
    val letters = mutableListOf<Letter>()
    val bodies = mutableMapOf<String, LetterBody>()
    val threads = mutableMapOf<String, MutableList<ThreadMessage>>()
    val markedRead = mutableListOf<String>()

    /** Every updateDraft call, so tests can check what was sent (the photo path and the clear flag). */
    val updates = mutableListOf<LetterUpdate>()
    var createCalls = 0

    /** Every seal call, also the refused ones. */
    var sealCalls = 0

    /** Thrown by seal only (the draft is saved first), so tests can see a failure after the save. */
    var sealError: Throwable? = null
    var error: Throwable? = null
    var sealedLimit: Int? = FREE_SEALED_LETTER_LIMIT
    var listCalls = 0
    private var counter = 0
    private val now: Instant = Instant.parse("2026-12-20T10:00:00Z")

    private fun failIfSet() {
        error?.let { throw it }
    }

    private fun find(id: String): Letter = letters.first { it.id == id }

    private fun replace(letter: Letter) {
        val index = letters.indexOfFirst { it.id == letter.id }
        letters[index] = letter
    }

    override suspend fun list(): List<Letter> {
        failIfSet()
        listCalls++
        return letters.filter { it.fromUser == me || !it.isDraft }.sortedByDescending { it.createdAt }
    }

    override suspend fun createDraft(
        occasion: String,
        title: String,
        body: String,
        openAt: Instant?,
        song: SongPick?,
    ): String {
        failIfSet()
        createCalls++
        val kind = LetterOccasion.fromKey(occasion) ?: LetterOccasion.Anytime
        val id = "letter-${++counter}"
        letters +=
            Letter(
                id = id,
                fromUser = me,
                toUser = partner,
                title = title,
                occasion = kind,
                trigger = if (kind.needsDate) LetterTrigger.Date else LetterTrigger.Anytime,
                openAt = openAt,
                triggerMoods = emptyList(),
                status = LetterStatus.Draft,
                sealedAt = null,
                deliveredAt = null,
                openedAt = null,
                createdAt = now.plusSeconds(counter.toLong()),
            )
        bodies[id] = LetterBody(id, body, null, songIdOf(song, null))
        return id
    }

    override suspend fun updateDraft(
        letterId: String,
        title: String,
        body: String,
        openAt: Instant?,
        photoPath: String?,
        clearPhoto: Boolean,
        song: SongPick?,
    ) {
        failIfSet()
        replace(find(letterId).copy(title = title, openAt = openAt))
        val kept = if (clearPhoto && photoPath == null) null else photoPath ?: bodies[letterId]?.photoPath
        bodies[letterId] = LetterBody(letterId, body, kept, songIdOf(song, bodies[letterId]?.songId))
        updates += LetterUpdate(letterId, photoPath, clearPhoto)
    }

    override suspend fun deleteDraft(letterId: String): String? {
        failIfSet()
        val letter = find(letterId)
        if (letter.fromUser != me) throw FloveServerException("NOT_FOUND")
        if (!letter.isDraft) throw FloveServerException("CONFLICT")
        letters.removeAll { it.id == letterId }
        return bodies.remove(letterId)?.photoPath
    }

    override suspend fun seal(letterId: String) {
        failIfSet()
        sealCalls++
        sealError?.let { throw it }
        // D-157: letters the partner has not opened yet, "any time" letters included
        val unopened = letters.count { it.fromUser == me && (it.isWaiting || it.isReady) }
        if (sealedLimit != null && unopened >= sealedLimit!!) throw FloveServerException("LIMIT_REACHED:sealed_letters")
        val letter = find(letterId)
        val anytime = letter.trigger == LetterTrigger.Anytime
        replace(
            letter.copy(
                status = if (anytime) LetterStatus.Delivered else LetterStatus.Sealed,
                sealedAt = now,
                deliveredAt = if (anytime) now else null,
            ),
        )
    }

    override suspend fun open(letterId: String) {
        failIfSet()
        val letter = find(letterId)
        if (letter.toUser != me || letter.status == LetterStatus.Opened) return
        if (letter.status != LetterStatus.Delivered) throw FloveServerException("CONFLICT")
        replace(letter.copy(status = LetterStatus.Opened, openedAt = now))
    }

    override suspend fun body(letterId: String): LetterBody? {
        failIfSet()
        val letter = letters.firstOrNull { it.id == letterId } ?: return null
        val mine = letter.fromUser == me
        val readable = mine || letter.status == LetterStatus.Delivered || letter.status == LetterStatus.Opened
        return if (readable) bodies[letterId] else null
    }

    override suspend fun thread(letterId: String): List<ThreadMessage> {
        failIfSet()
        return threads[letterId].orEmpty()
    }

    override suspend fun postMessage(
        letterId: String,
        authorId: String,
        body: String,
    ): ThreadMessage {
        failIfSet()
        val message = ThreadMessage("msg-${++counter}", letterId, authorId, body, now)
        threads.getOrPut(letterId) { mutableListOf() }.add(message)
        return message
    }

    override suspend fun markRead(letterId: String) {
        failIfSet()
        markedRead += letterId
    }
}

/** What the server ends up with: a new song gets the id `new-<its id>` (the songs' own fake doesn't know it). */
private fun songIdOf(
    pick: SongPick?,
    before: String?,
): String? =
    when (pick) {
        null -> before
        SongPick.Remove -> null
        is SongPick.Ours -> pick.songId
        is SongPick.New -> "new-${pick.ref.id}"
    }

/** One updateDraft call as the fake saw it. */
data class LetterUpdate(
    val letterId: String,
    val photoPath: String?,
    val clearPhoto: Boolean,
)

/** A photo encoder that turns every file into a tiny WebP-shaped byte array (tests never decode images). */
class FakePhotoEncoder : PhotoEncoder {
    override fun encode(file: File): EncodedPhoto? =
        EncodedPhoto(bytes = FAKE_PHOTO_BYTES, width = FAKE_PHOTO_WIDTH, height = FAKE_PHOTO_HEIGHT)
}

private val FAKE_PHOTO_BYTES = "fake".toByteArray()
private const val FAKE_PHOTO_WIDTH = 64
private const val FAKE_PHOTO_HEIGHT = 48
