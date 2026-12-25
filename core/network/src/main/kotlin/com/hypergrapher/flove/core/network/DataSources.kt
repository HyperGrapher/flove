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
import com.hypergrapher.flove.core.model.calendar.EventAnswer
import com.hypergrapher.flove.core.model.calendar.EventAnswerState
import com.hypergrapher.flove.core.model.calendar.EventDraft
import com.hypergrapher.flove.core.model.calendar.EventOccurrence
import com.hypergrapher.flove.core.model.calendar.EventSnapshot
import com.hypergrapher.flove.core.model.calendar.HiddenEvent
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.games.DeckPrompts
import com.hypergrapher.flove.core.model.games.ExploreState
import com.hypergrapher.flove.core.model.games.GameHistory
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.GrowthWish
import com.hypergrapher.flove.core.model.games.LearnedSummary
import com.hypergrapher.flove.core.model.letters.Letter
import com.hypergrapher.flove.core.model.letters.LetterBody
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.OnThisDayMemory
import com.hypergrapher.flove.core.model.music.MomentSong
import com.hypergrapher.flove.core.model.music.MomentSource
import com.hypergrapher.flove.core.model.music.ResolvedSong
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongPick
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongSearch
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyVersion
import com.hypergrapher.flove.core.model.rituals.Appreciation
import com.hypergrapher.flove.core.model.rituals.FeelingsState
import com.hypergrapher.flove.core.model.rituals.NudgeResult
import com.hypergrapher.flove.core.model.rituals.OwnDayRating
import com.hypergrapher.flove.core.model.rituals.TonightState
import com.hypergrapher.flove.core.model.streak.CoupleStats
import com.hypergrapher.flove.core.model.streak.StreakState
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate

// Thin, mockable seams over the backend client. They throw; repositories wrap calls with runCatchingFlove.

/** What an emailed 6-digit code is for. */
enum class EmailCodePurpose { SignUp, Recovery }

interface AuthDataSource {
    /** Unknown while the stored session loads, then SignedOut or SignedIn. */
    val sessionState: Flow<SessionState>

    /**
     * Creates the account and sends a confirmation code. [locale] ("en" or "de") goes into the user metadata, so the
     * profile starts in the right language. Throws [EmailAlreadyRegisteredException] if registered.
     */
    suspend fun signUpWithEmail(
        email: String,
        password: String,
        locale: String,
    )

    suspend fun signInWithEmail(
        email: String,
        password: String,
    )

    /** A correct code signs the user in. */
    suspend fun verifyEmailCode(
        email: String,
        code: String,
        purpose: EmailCodePurpose,
    )

    suspend fun resendSignUpCode(email: String)

    suspend fun sendPasswordResetCode(email: String)

    suspend fun updatePassword(newPassword: String)

    /** [rawNonce] is the unhashed nonce whose SHA-256 was given to Google. */
    suspend fun signInWithGoogle(
        idToken: String,
        rawNonce: String,
    )

    /** The signed-in account as the last session knows it, or null while signed out. */
    suspend fun account(): AccountInfo?

    /** Ends the session on the server, and on this phone even when there is no connection. */
    suspend fun signOut()
}

/** How the signed-in person gets in. [googleId] is Google's own id of the linked account. */
data class AccountInfo(
    val email: String,
    val hasPassword: Boolean,
    val googleId: String?,
)

/** The export and the end of an account (Edge Functions, docs/design/02-backend.md 4.12). */
interface AccountDataSource {
    /** Collects my data on the server; the answer is a private link to the file. */
    suspend fun requestExport(): String

    suspend fun download(url: String): ByteArray

    /** Deletes my account for good. Raises `REAUTH_REQUIRED` when the last sign-in is too long ago. */
    suspend fun deleteAccount()
}

/** Sign-up for an email that already has an account (the server hides this by returning a user without identities). */
class EmailAlreadyRegisteredException : RuntimeException("FLOVE:EMAIL_IN_USE")

interface ProfileDataSource {
    suspend fun fetchProfile(userId: String): Profile?

    suspend fun updateProfile(
        userId: String,
        patch: ProfilePatch,
    ): Profile

    /** `set_my_locale_and_timezone`: the phone's language ("en"/"de") and IANA time zone (review H1). */
    suspend fun setLocaleAndTimezone(
        locale: String,
        timezone: String,
    )

    /** `set_onboarding_step`: only ever moves forward. Returns the stored step. */
    suspend fun setOnboardingStep(step: Int): Int

    /** `set_together_since`; null clears it. */
    suspend fun setTogetherSince(day: LocalDate?)
}

interface PairingDataSource {
    /** My open, unexpired code, or null. */
    suspend fun currentInvite(userId: String): Invite?

    /** `create_invite`: replaces any older open code of mine. */
    suspend fun createInvite(): Invite

    /** `preview_invite`. Throws a `FLOVE:` error for a code that cannot be used. */
    suspend fun previewInvite(code: String): InvitePreview

    /** `accept_invite`: pairs us. Throws a `FLOVE:` error for a code that cannot be used. */
    suspend fun acceptInvite(code: String)

    suspend fun unpair()
}

@Suppress("TooManyFunctions") // one line per bucket and direction
interface StorageDataSource {
    /** Uploads [bytes] to the private `avatars` bucket at [path] (`{userId}/{uuid}.webp`). */
    suspend fun uploadAvatar(
        path: String,
        bytes: ByteArray,
        /** Replaces a file already there: a retry after a lost answer must not be refused. */
        overwrite: Boolean = false,
    )

    suspend fun deleteAvatar(path: String)

    /** A signed URL valid for about an hour. */
    suspend fun signedAvatarUrl(path: String): String

    /**
     * Uploads a memory photo to the private `couple-media` bucket at [path]
     * (`{couple}/memories/{memory}/{id}.webp`).
     */
    suspend fun uploadMemoryPhoto(
        path: String,
        bytes: ByteArray,
        /** Replaces a file already there: a retry after a lost answer must not be refused. */
        overwrite: Boolean = false,
    )

    /** Deletes memory photos the server no longer lists; the caller retries the ones that fail. */
    suspend fun deleteMemoryPhotos(paths: List<String>)

    /** A signed URL for a memory photo, valid for about an hour. */
    suspend fun signedMemoryPhotoUrl(path: String): String

    /**
     * Uploads a letter photo to the private `couple-media` bucket at [path] (`{couple}/letters/{uuid}.webp`). The
     * receiver cannot read it before the letter is delivered (storage policy, 02-backend.md 4.8).
     */
    suspend fun uploadLetterPhoto(
        path: String,
        bytes: ByteArray,
    )

    /** Deletes letter photo objects (a removed or replaced photo, a deleted draft); the uploader may delete. */
    suspend fun deleteLetterPhotos(paths: List<String>)

    /** A signed URL for a letter photo, valid for about an hour. */
    suspend fun signedLetterPhotoUrl(path: String): String

    /** Uploads a hum to the private `couple-audio` bucket at the path `create_round` answered with. Never replaces. */
    suspend fun uploadHum(
        path: String,
        bytes: ByteArray,
    )

    /** Only the hummer's own recordings. */
    suspend fun deleteHums(paths: List<String>)

    /** A signed URL for a hum, valid for about an hour. */
    suspend fun signedHumUrl(path: String): String
}

/**
 * Memories: the couple's shared moments (docs/design/02-backend.md 4.7). Writes are functions; reads are the list.
 */
interface MemoriesDataSource {
    /** Every memory of my couple, newest first, with its photos and sides. */
    suspend fun list(): List<Memory>

    /** `create_memory`: a memory with an optional first side (my side). Returns its id; photos come afterwards. */
    suspend fun create(
        title: String,
        happenedOn: LocalDate?,
        placeName: String?,
        side: String?,
        position: GeoPoint? = null,
        song: SongPick? = null,
    ): String

    /** `update_memory`: the creator only. */
    suspend fun update(
        memoryId: String,
        title: String,
        happenedOn: LocalDate,
        placeName: String?,
        position: GeoPoint? = null,
        song: SongPick? = null,
    )

    /** `set_memory_side`: writes or replaces my side. */
    suspend fun setSide(
        memoryId: String,
        body: String,
    )

    /**
     * `ask_memory_side`: asks my partner for their side. Refused as `CONFLICT` when they already wrote one and as
     * `LIMIT_REACHED:ask_pace` within 12 hours of the last ask for the same memory.
     */
    suspend fun askForSide(memoryId: String)

    /** `add_memory_photo`: registers an uploaded photo. Idempotent for the same [path]; returns the photo's id. */
    suspend fun addPhoto(
        memoryId: String,
        path: String,
        width: Int,
        height: Int,
    ): String

    /** `remove_memory_photo`: the creator only. Returns the storage path, which the caller deletes. */
    suspend fun removePhoto(photoId: String): String

    /** `delete_memory`: the creator only. Returns the storage paths of its photos, which the caller deletes. */
    suspend fun delete(memoryId: String): List<String>

    /** `on_this_day`: memories from earlier years on today's month and day. */
    suspend fun onThisDay(): List<OnThisDayMemory>
}

/** Our songs and the Songs of the moment (docs/design/02-backend.md 4.13). Writes are functions. */
@Suppress("TooManyFunctions") // one per server function
interface SongsDataSource {
    /** `song_list`: newest first, before [before], at most [limit]. */
    suspend fun list(
        before: Instant? = null,
        limit: Int = SONG_PAGE_SIZE,
    ): List<Song>

    /** `moment_songs`: at most one per person. */
    suspend fun moments(): List<MomentSong>

    /** The Edge Function `music`: what [text] points at. Fails with `INVALID:link` when it is no song. */
    suspend fun resolve(text: String): ResolvedSong

    /** `share_song`: into Our songs, and with [today] as my pick of the day. Returns its id. */
    suspend fun share(
        song: SongDraft,
        today: Boolean,
    ): String

    /** `edit_song`: the sharer only. */
    suspend fun edit(
        songId: String,
        title: String?,
        artist: String?,
        note: String?,
    )

    /** `delete_song`: the sharer only. */
    suspend fun delete(songId: String)

    /** `react_song`: my partner's song only; null takes it back. */
    suspend fun react(
        songId: String,
        reaction: SongReaction?,
    )

    /** `set_moment_song`: replaces mine. [setAt] puts an earlier one back with its time (Undo). */
    suspend fun setMoment(
        song: SongDraft,
        source: MomentSource,
        setAt: Instant? = null,
    )

    suspend fun clearMoment()

    /** `keep_moment_song`: puts [userId]'s Song of the moment into Our songs under their name, once. */
    suspend fun keepMoment(userId: String)

    /** The Edge Function `music`: the names of what this build of the server can do right now. */
    suspend fun parts(): Set<String>

    /** The Edge Function `music`: songs called [query] at [service], from the [offset]th on (Spotify only). */
    suspend fun search(
        query: String,
        service: SongService,
        offset: Int = 0,
    ): SongSearch

    /** The Edge Function `music`: looks for the Spotify version of a song of YouTube Music and keeps the answer. */
    suspend fun match(youtubeId: String): SpotifyVersion?

    /** `set_our_song`: either of us; null takes it off. */
    suspend fun setOurSong(songId: String?)

    /** `set_music_ability`: whether my Spotify can start a chosen song; null once it is disconnected. */
    suspend fun setMusicAbility(canPlay: Boolean?)

    companion object {
        const val SONG_PAGE_SIZE = 200
    }
}

/** A song on its way to the server; the names are own words, null where the service's are used. */
data class SongDraft(
    val ref: SongRef,
    val title: String? = null,
    val artist: String? = null,
    val note: String? = null,
)

interface CoupleDataSource {
    /** My active couple and my partner's profile in one call (`get_my_couple`), or null while I am not paired. */
    suspend fun fetchMyCouple(): MyCouple?

    /** Server-side couple day (`couple_today`), never computed on the phone. */
    suspend fun coupleToday(coupleId: String): LocalDate

    suspend fun nextDayStart(coupleId: String): Instant

    /** `update_couple_settings`: null leaves a value as it is. Returns the couple as it is now. */
    suspend fun updateSettings(patch: CoupleSettingsPatch): MyCouple?
}

/** What either partner can change for both. [dayStart] is minutes after midnight. */
data class CoupleSettingsPatch(
    val dayStart: Int? = null,
    val togetherSince: LocalDate? = null,
    val timezone: String? = null,
)

/** The answer of `get_my_couple`; [partner] is null when the server could not show the partner's profile. */
data class MyCouple(
    val snapshot: CoupleSnapshot,
    val partner: Profile?,
)

interface FeedDataSource {
    /** Newest events first, ordered by (created_at, id). [before] is the last event of the previous page. */
    suspend fun fetchEvents(
        coupleId: String,
        limit: Int = FEED_PAGE_SIZE,
        before: FeedCursor? = null,
    ): List<FeedEvent>

    /** Marks these events read for the signed-in user (the server ignores events of other couples). */
    suspend fun markRead(ids: List<String>)

    /** Marks every event of my couple read for me. */
    suspend fun markAllRead()

    companion object {
        const val FEED_PAGE_SIZE = 50
    }
}

/** A hint that something changed. Never the truth: repositories refetch (docs/design/01-architecture.md §4.1). */
sealed interface RealtimeSignal {
    data class FeedEventInserted(
        val type: String?,
    ) : RealtimeSignal

    data object CoupleChanged : RealtimeSignal

    /** The channel is joined, for the first time or again after a drop: events may have been missed (review M7). */
    data object Subscribed : RealtimeSignal
}

interface RealtimeDataSource {
    /**
     * Collecting opens the couple's channel and subscribes; cancelling the collection unsubscribes.
     * Throws if the connection drops, so the caller can reconnect with backoff.
     */
    fun coupleSignals(coupleId: String): Flow<RealtimeSignal>

    /** Emits when somebody joins my couple (a row for [userId] appears in `couple_members`); for the pairing screen. */
    fun partnerJoined(userId: String): Flow<Unit>
}

/** The test partner bot (dev builds, tester accounts; every call raises `FLOVE:FORBIDDEN` for everybody else). */
interface DevPartnerDataSource {
    suspend fun status(): DevPartnerStatus

    /** Creates the fake partner and pairs it with me. */
    suspend fun create()

    /** Unpairs and deletes the fake partner. */
    suspend fun remove()

    suspend fun act(
        action: String,
        args: String = "{}",
    ): DevActionResult

    suspend fun doEverything(): List<DevActionResult>
}

/** Daily questions, answers and threads (docs/design/02-backend.md 4.2 and 4.3). */
interface QuestionsDataSource {
    /** Today's set for my couple, created on first call; the same for both partners. */
    suspend fun todaySet(): DailySet

    /** The set that holds one daily item (any day of my couple); `NOT_FOUND` when there is none (review M08 H3). */
    suspend fun setOfItem(itemId: String): DailySet

    suspend fun submitAnswer(
        setId: String,
        questionId: String,
        choice: Int?,
        text: String?,
    )

    /** Answers the reveal rule shows me for one question: mine, and my partner's once I answered. */
    suspend fun answers(
        setId: String,
        questionId: String,
    ): List<Answer>

    suspend fun thread(itemId: String): List<ThreadMessage>

    suspend fun postMessage(
        itemId: String,
        authorId: String,
        body: String,
    ): ThreadMessage

    suspend fun markRead(itemId: String)

    /** Past days with both answers, newest first (premium; `PREMIUM_REQUIRED` for free couples). */
    suspend fun history(
        beforeDay: LocalDate?,
        maxDays: Int,
    ): List<HistoryDay>
}

/** The shared streak and the couple's counts (`streak_state()`, `couple_stats()`; docs/design/02-backend.md §4.6). */
interface StreakDataSource {
    suspend fun state(): StreakState

    suspend fun stats(): CoupleStats
}

/**
 * The evening ritual: Tonight's state, the day rating and mood, appreciations and nudges (docs/design/02-backend.md
 * §4.5). Writes raise `FLOVE:` errors, which the repository maps with [runCatchingFlove].
 */
@Suppress("TooManyFunctions") // one RPC per ritual action
interface RitualsDataSource {
    /** `tonight_state`: today's couple day with the reveal rule applied. */
    suspend fun tonight(): TonightState

    /** `rate_day`: one rating per user per day (locked once the partner rated). Returns the new state. */
    suspend fun rateDay(
        rating: Int,
        line: String?,
    ): TonightState

    /** `feelings_state`: what each of us shares right now (12 hours or until the couple day ends). */
    suspend fun feelings(): FeelingsState

    /** `clear_mood`: stop sharing at once. Returns the new state. */
    suspend fun clearMood(): FeelingsState

    /** `ask_feeling`: asks the partner how they are; refused as `LIMIT_REACHED:ask_pace` within the hour. */
    suspend fun askFeeling()

    /** `set_mood`: shares a feeling (any time of day), with an optional note. */
    suspend fun setMood(
        mood: String,
        note: String?,
    )

    /** `send_appreciation`: free accounts get five per couple day (`LIMIT_REACHED:appreciations`). */
    suspend fun sendAppreciation(body: String)

    /** `heart_appreciation`: only the recipient can heart it. Returns false when it was already hearted. */
    suspend fun heartAppreciation(id: String): Boolean

    /** `send_nudge`: refused as `LIMIT_REACHED:nudge_pace` or `LIMIT_REACHED:nudges`. */
    suspend fun sendNudge(): NudgeResult

    /** How many nudges I sent on [day] (RLS: the couple's rows; counted for my own user id). */
    suspend fun nudgesSentToday(
        userId: String,
        day: LocalDate,
    ): Int

    /** The Jar: the couple's appreciations, newest first, at most [limit]. */
    suspend fun appreciations(limit: Int): List<Appreciation>

    /** My own ratings on or after [from] (RLS: my rows only), so "Needs you" knows what I have rated. */
    suspend fun myRatings(
        userId: String,
        from: LocalDate,
    ): List<OwnDayRating>
}

/** Premium entitlement actions (docs/design/07-premium.md 3). The entitlement itself is read from the couple row. */
interface PremiumDataSource {
    /** Tester accounts only (`FORBIDDEN` otherwise): switches test premium for my couple; returns the new source. */
    suspend fun setTestPremium(enabled: Boolean): PremiumSource
}

/** Device tokens, notification preferences and the test push (docs/design/09-notifications.md). */
interface PushDataSource {
    /** `register_push_token`: this phone's FCM token, for the signed-in account. */
    suspend fun registerToken(
        token: String,
        label: String,
    )

    /** `set_push_token_widgets`: whether this phone has a widget, so the server may wake it silently (M18). */
    suspend fun setTokenWidgets(
        token: String,
        on: Boolean,
    )

    /** `unregister_push_token`: called on sign-out, before the session ends. */
    suspend fun unregisterToken(token: String)

    /** `get_notification_prefs`. */
    suspend fun fetchPrefs(): NotificationPrefs

    /** `set_notification_prefs`: replaces all preferences of the account. */
    suspend fun savePrefs(prefs: NotificationPrefs)

    /** `send_test_push`: queues a push to my own devices and returns how many devices are registered. */
    suspend fun sendTestPush(): Int

    /** The caller's rows in `push_tokens` (RLS: own rows only). */
    suspend fun registeredDevices(): Int

    /** `dev_new_day_now` (testers on the dev project): true when today's "New questions are here" went out now. */
    suspend fun devNewDayNow(): Boolean
}

/**
 * Letters (docs/design/02-backend.md 4.8). Reads are the list and a body; writes are functions. A body is readable
 * by the sender, and by the receiver only once the letter is delivered (RLS).
 */
interface LettersDataSource {
    /** Every letter the caller may see (their own drafts, the partner's letters once sealed), newest first. */
    suspend fun list(): List<Letter>

    /** Creates a draft for [occasion] (a `LetterOccasion` key) and returns its id. */
    suspend fun createDraft(
        occasion: String,
        title: String,
        body: String,
        openAt: Instant?,
        song: SongPick? = null,
    ): String

    /**
     * Replaces a draft's title, body and time. A null [photoPath] keeps the photo the draft has; [clearPhoto] removes
     * it (M1).
     */
    suspend fun updateDraft(
        letterId: String,
        title: String,
        body: String,
        openAt: Instant?,
        photoPath: String?,
        clearPhoto: Boolean = false,
        song: SongPick? = null,
    )

    /** Deletes a draft (the sender only) and returns the path of its photo object, or null (M8). */
    suspend fun deleteDraft(letterId: String): String?

    /** Seals a draft: it waits on the server until its time or mood, or is delivered at once (anytime). */
    suspend fun seal(letterId: String)

    /** The receiver opens a delivered letter (or a due date letter); the first open is the one that counts. */
    suspend fun open(letterId: String)

    /** The text and photo of a letter; null when the caller may not read it yet. */
    suspend fun body(letterId: String): LetterBody?

    /** The thread under a letter, oldest first. */
    suspend fun thread(letterId: String): List<ThreadMessage>

    /** Posts a thread message under a delivered or opened letter; [authorId] is the caller. */
    suspend fun postMessage(
        letterId: String,
        authorId: String,
        body: String,
    ): ThreadMessage

    /** Marks the letter's thread read for me. */
    suspend fun markRead(letterId: String)
}

/** The calendar (M13, docs/design/02-backend.md 4.9). Writes return after the server accepted them. */
@Suppress("TooManyFunctions") // one per server function
interface CalendarDataSource {
    /** The couple's events that happen between [from] and [to] (inclusive, in the couple's time zone), not hidden. */
    suspend fun occurrences(
        from: LocalDate,
        to: LocalDate,
    ): List<EventOccurrence>

    /** One event in full: its base times and both answers. */
    suspend fun event(id: String): EventSnapshot

    /** The couple's events (not hidden) with my answer, for the phone's copy and the feed's Needs you rule. */
    suspend fun answerStates(): List<EventAnswerState>

    /** The next event flagged "We'll be together", or null. */
    suspend fun nextTogether(): NextTogether?

    /** Creates an event and returns its id. */
    suspend fun create(draft: EventDraft): String

    /** Replaces every field of an event (the creator only). */
    suspend fun update(
        id: String,
        draft: EventDraft,
    )

    suspend fun delete(id: String)

    suspend fun respond(
        id: String,
        answer: EventAnswer,
    )

    /** Hides or shows an automatic event (a birthday or the anniversary). */
    suspend fun setHidden(
        id: String,
        hidden: Boolean,
    )

    /** The automatic events that are hidden now. */
    suspend fun hiddenEvents(): List<HiddenEvent>

    /** My birthday, or null to clear it. */
    suspend fun setBirthday(day: LocalDate?)
}

/** Explore and games (M14, docs/design/02-backend.md 4.10). Every rule is on the server; the app only asks. */
@Suppress("TooManyFunctions") // one per server function
interface GamesDataSource {
    suspend fun exploreState(): ExploreState

    suspend fun deckPrompts(deckKey: String): DeckPrompts

    /** Sets my comfort level and returns the couple's shared one. */
    suspend fun setComfort(level: Int): Int

    /** Starts a round, or returns the open one of that deck. */
    suspend fun startRound(
        deckKey: String,
        live: Boolean,
    ): String

    suspend fun round(roundId: String): GameRound

    suspend fun answer(
        promptId: String,
        role: String,
        value: GameValue,
    )

    /** Passes one role, or without a role the whole card. */
    suspend fun pass(
        promptId: String,
        role: String?,
    )

    /** A check-up's area and wish, before [finishTurn]. */
    suspend fun setGrowth(
        roundId: String,
        growth: GrowthWish,
    )

    suspend fun finishTurn(roundId: String)

    suspend fun startExperiment(
        roundId: String,
        fromUserId: String,
    )

    suspend fun setExperimentStatus(
        experimentId: String,
        status: String,
    )

    suspend fun setPauseWord(word: String)

    suspend fun learnedSummary(): LearnedSummary

    suspend fun markRevealed(roundId: String)

    suspend fun react(
        promptId: String,
        reaction: String?,
    )

    suspend fun nudge(roundId: String)

    suspend fun endRound(roundId: String)

    suspend fun deleteAnswer(
        promptId: String,
        role: String,
    )

    suspend fun setAnswerPrivate(
        promptId: String,
        role: String,
        private: Boolean,
    )

    suspend fun history(
        before: Instant?,
        typeKey: String?,
    ): GameHistory

    /** The thread under an open card, oldest first. */
    suspend fun thread(promptId: String): List<ThreadMessage>

    suspend fun postMessage(
        promptId: String,
        authorId: String,
        body: String,
    ): ThreadMessage

    suspend fun markThreadRead(promptId: String)
}

/** Where somebody is while Home, Explore or a round is on their screen; never what they type. */
@Serializable
data class GamePlace(
    val user: String,
    val screen: String,
    @SerialName("round_id") val roundId: String? = null,
) {
    companion object {
        const val EXPLORE = "explore"
        const val HOME = "home"
        const val ROUND = "round"
    }
}

/** A card just opened in a live round: the other phone turns it at the same moment. */
@Serializable
data class CardFlip(
    @SerialName("round_id") val roundId: String,
    @SerialName("prompt_id") val promptId: String,
)

sealed interface GamesRoomEvent {
    /** Everybody in the room right now, me included. */
    data class Present(
        val places: List<GamePlace>,
    ) : GamesRoomEvent

    data class Flip(
        val flip: CardFlip,
    ) : GamesRoomEvent
}

/** The couple's private realtime room `games:<couple_id>` (docs/design/13-explore-games.md §8). */
interface GamesRoomDataSource {
    /** Joins the room while collected and shows [place]; [flips] reach the partner. Throws when the line drops. */
    fun room(
        coupleId: String,
        place: Flow<GamePlace>,
        flips: Flow<CardFlip>,
    ): Flow<GamesRoomEvent>
}
