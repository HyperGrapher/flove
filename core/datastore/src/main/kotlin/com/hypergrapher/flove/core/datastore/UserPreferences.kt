package com.hypergrapher.flove.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import javax.inject.Singleton

/** Small local settings. Per-user values are removed by [clearUserData] on sign-out. */
@Suppress("TooManyFunctions") // one setter per stored value
interface UserPreferences {
    /** The app version code the user last saw ("what's new" later). */
    val lastSeenVersionCode: Flow<Int>

    suspend fun setLastSeenVersionCode(code: Int)

    /** The welcome pager was shown; it must not restart from slide 1 after a sign-out (architecture §5). */
    val introSeen: Flow<Boolean>

    suspend fun setIntroSeen(seen: Boolean)

    /** An invite code from a tapped `flove://invite/{code}` link, kept until the user is signed in and set up. */
    val pendingInviteCode: Flow<String?>

    suspend fun setPendingInviteCode(code: String?)

    /** Question items whose match celebration (heart burst) already played, so it plays once per question (M05). */
    val celebratedReveals: Flow<Set<String>>

    suspend fun markRevealCelebrated(itemId: String)

    /** The daily set whose answers I opened last, so Home stops sending me there (per user). */
    val openedAnswersSet: Flow<String?>

    suspend fun setOpenedAnswersSet(setId: String)

    /** The streak milestone feed event whose heart burst already played on this phone (M10; cleared on sign-out). */
    val celebratedStreakEvent: Flow<String?>

    suspend fun setCelebratedStreakEvent(eventId: String)

    /**
     * The user id the local cache (Room and the files next to it) belongs to. It survives [clearUserData] on purpose:
     * a late write after a wipe is then still recognised as another user's data when someone else signs in (H2).
     */
    val cacheOwner: Flow<String?>

    suspend fun setCacheOwner(userId: String)

    /** M18: a password-reset code signed the user in, but the new password isn't saved yet (survives a restart). */
    val passwordResetPending: Flow<Boolean>

    suspend fun setPasswordResetPending(pending: Boolean)

    /** The feed's filters as stored JSON (per user: cleared on sign-out). */
    val feedFilters: Flow<String?>

    suspend fun setFeedFilters(json: String)

    /** The game types whose intro I have seen, so each partner sees each one once (per user; review M14 L4). */
    val seenGameIntros: Flow<Set<String>>

    suspend fun markGameIntroSeen(typeKey: String)

    /**
     * Whether one of Flove's widgets is on the home screen (M18, review M1). It is about this phone, not the account,
     * so [clearUserData] keeps it.
     */
    val widgetsPlaced: Flow<Boolean>

    suspend fun setWidgetsPlaced(placed: Boolean)

    /** A song shared to Flove before there is a partner to share it with (M21A), kept like [pendingInviteCode]. */
    val pendingSong: Flow<PendingSong?>

    suspend fun setPendingSong(song: PendingSong?)

    /** Our songs as covers instead of a list (M21A). */
    val songsAsCovers: Flow<Boolean>

    suspend fun setSongsAsCovers(covers: Boolean)

    /** "Connect Spotify" is on (M21B): Flove may talk to the Spotify app on this phone. */
    val spotifyConnected: Flow<Boolean>

    suspend fun setSpotifyConnected(connected: Boolean)

    /** "Play songs with memories and letters" (M21C). */
    val songsWithMoments: Flow<Boolean>

    suspend fun setSongsWithMoments(play: Boolean)

    /** My answers to "Is this the same song?", by `YouTube id:Spotify id` (M21C). */
    val sameSongs: Flow<Map<String, Boolean>>

    suspend fun setSameSong(
        pair: String,
        same: Boolean,
    )

    /** The question to Spotify that is open in the browser (M21F); it survives the end of the process. */
    val spotifyAsk: Flow<SpotifyAsk?>

    suspend fun setSpotifyAsk(ask: SpotifyAsk?)

    /** Removes everything that belongs to the signed-in user, keeps device-level flags like [introSeen]. */
    suspend fun clearUserData()
}

/** What a music app shared: the text with the link, and the song's name if the app sent one. */
data class PendingSong(
    val text: String,
    val subject: String? = null,
)

/** [state] comes back with Spotify's answer, [verifier] proves that this phone asked, [part] is what it was for. */
data class SpotifyAsk(
    val state: String,
    val verifier: String,
    val part: String?,
    val atMs: Long,
)

private const val YES = '+'
private const val NO = '-'
private const val ASK_WORDS = 4

internal object PreferenceKeys {
    val pendingSongText = stringPreferencesKey("pending_song_text")
    val pendingSongSubject = stringPreferencesKey("pending_song_subject")
    val songsAsCovers = booleanPreferencesKey("songs_as_covers")
    val spotifyAsk = stringPreferencesKey("spotify_ask")
    val spotifyConnected = booleanPreferencesKey("spotify_connected")
    val songsWithMoments = booleanPreferencesKey("songs_with_moments")
    val sameSongs =
        androidx.datastore.preferences.core
            .stringSetPreferencesKey("same_songs")
    val lastSeenVersionCode = intPreferencesKey("last_seen_version_code")
    val introSeen = booleanPreferencesKey("intro_seen")
    val pendingInviteCode = stringPreferencesKey("pending_invite_code")
    val cacheOwner = stringPreferencesKey("cache_owner")
    val widgetsPlaced = booleanPreferencesKey("widgets_placed")
    val passwordResetPending = booleanPreferencesKey("password_reset_pending")
    val feedFilters = stringPreferencesKey("feed_filters")
    val seenGameIntros =
        androidx.datastore.preferences.core
            .stringSetPreferencesKey("seen_game_intros")
    val celebratedStreakEvent = stringPreferencesKey("celebrated_streak_event")
    val openedAnswersSet = stringPreferencesKey("opened_answers_set")
    val celebratedReveals =
        androidx.datastore.preferences.core
            .stringSetPreferencesKey("celebrated_reveals")
}

class DataStoreUserPreferences(
    private val store: DataStore<Preferences>,
) : UserPreferences {
    // L11: a damaged preferences file reads as empty instead of crashing the collector.
    private val data: Flow<Preferences> =
        store.data.catch { if (it is java.io.IOException) emit(emptyPreferences()) else throw it }

    override val lastSeenVersionCode: Flow<Int> = data.map { it[PreferenceKeys.lastSeenVersionCode] ?: 0 }

    override suspend fun setLastSeenVersionCode(code: Int) {
        store.edit { it[PreferenceKeys.lastSeenVersionCode] = code }
    }

    override val introSeen: Flow<Boolean> = data.map { it[PreferenceKeys.introSeen] ?: false }

    override suspend fun setIntroSeen(seen: Boolean) {
        store.edit { it[PreferenceKeys.introSeen] = seen }
    }

    override val pendingInviteCode: Flow<String?> = data.map { it[PreferenceKeys.pendingInviteCode] }

    override suspend fun setPendingInviteCode(code: String?) {
        store.edit {
            if (code ==
                null
            ) {
                it.remove(PreferenceKeys.pendingInviteCode)
            } else {
                it[PreferenceKeys.pendingInviteCode] = code
            }
        }
    }

    override val celebratedReveals: Flow<Set<String>> =
        data.map {
            it[PreferenceKeys.celebratedReveals].orEmpty()
        }

    override suspend fun markRevealCelebrated(itemId: String) {
        store.edit { it[PreferenceKeys.celebratedReveals] = it[PreferenceKeys.celebratedReveals].orEmpty() + itemId }
    }

    override val openedAnswersSet: Flow<String?> = data.map { it[PreferenceKeys.openedAnswersSet] }

    override suspend fun setOpenedAnswersSet(setId: String) {
        store.edit { it[PreferenceKeys.openedAnswersSet] = setId }
    }

    override val celebratedStreakEvent: Flow<String?> = data.map { it[PreferenceKeys.celebratedStreakEvent] }

    override suspend fun setCelebratedStreakEvent(eventId: String) {
        store.edit { it[PreferenceKeys.celebratedStreakEvent] = eventId }
    }

    override val cacheOwner: Flow<String?> = data.map { it[PreferenceKeys.cacheOwner] }

    override suspend fun setCacheOwner(userId: String) {
        store.edit { it[PreferenceKeys.cacheOwner] = userId }
    }

    override val passwordResetPending: Flow<Boolean> =
        data.map { it[PreferenceKeys.passwordResetPending] ?: false }

    override suspend fun setPasswordResetPending(pending: Boolean) {
        store.edit { it[PreferenceKeys.passwordResetPending] = pending }
    }

    override val feedFilters: Flow<String?> = data.map { it[PreferenceKeys.feedFilters] }

    override suspend fun setFeedFilters(json: String) {
        store.edit { it[PreferenceKeys.feedFilters] = json }
    }

    override val seenGameIntros: Flow<Set<String>> = data.map { it[PreferenceKeys.seenGameIntros].orEmpty() }

    override suspend fun markGameIntroSeen(typeKey: String) {
        store.edit { it[PreferenceKeys.seenGameIntros] = it[PreferenceKeys.seenGameIntros].orEmpty() + typeKey }
    }

    override val widgetsPlaced: Flow<Boolean> = data.map { it[PreferenceKeys.widgetsPlaced] ?: false }

    override suspend fun setWidgetsPlaced(placed: Boolean) {
        store.edit { it[PreferenceKeys.widgetsPlaced] = placed }
    }

    override val pendingSong: Flow<PendingSong?> =
        data.map { stored ->
            stored[PreferenceKeys.pendingSongText]?.let { PendingSong(it, stored[PreferenceKeys.pendingSongSubject]) }
        }

    override suspend fun setPendingSong(song: PendingSong?) {
        store.edit {
            it.remove(PreferenceKeys.pendingSongText)
            it.remove(PreferenceKeys.pendingSongSubject)
            if (song != null) it[PreferenceKeys.pendingSongText] = song.text
            song?.subject?.let { subject -> it[PreferenceKeys.pendingSongSubject] = subject }
        }
    }

    override val songsAsCovers: Flow<Boolean> = data.map { it[PreferenceKeys.songsAsCovers] ?: false }

    override suspend fun setSongsAsCovers(covers: Boolean) {
        store.edit { it[PreferenceKeys.songsAsCovers] = covers }
    }

    override val songsWithMoments: Flow<Boolean> = data.map { it[PreferenceKeys.songsWithMoments] ?: false }

    override suspend fun setSongsWithMoments(play: Boolean) {
        store.edit { it[PreferenceKeys.songsWithMoments] = play }
    }

    override val sameSongs: Flow<Map<String, Boolean>> =
        data.map { stored ->
            stored[PreferenceKeys.sameSongs].orEmpty().associate { it.dropLast(1) to it.endsWith(YES) }
        }

    override suspend fun setSameSong(
        pair: String,
        same: Boolean,
    ) {
        store.edit {
            val others = it[PreferenceKeys.sameSongs].orEmpty().filterNot { row -> row.dropLast(1) == pair }
            it[PreferenceKeys.sameSongs] = (others + (pair + if (same) YES else NO)).toSet()
        }
    }

    override val spotifyConnected: Flow<Boolean> = data.map { it[PreferenceKeys.spotifyConnected] ?: false }

    override suspend fun setSpotifyConnected(connected: Boolean) {
        store.edit { it[PreferenceKeys.spotifyConnected] = connected }
    }

    override val spotifyAsk: Flow<SpotifyAsk?> =
        data.map { stored ->
            // neither of the four can hold a space
            val words = stored[PreferenceKeys.spotifyAsk]?.split(' ').orEmpty()
            if (words.size == ASK_WORDS) {
                SpotifyAsk(words[0], words[1], words[2].takeIf { it != "-" }, words[ASK_WORDS - 1].toLong())
            } else {
                null
            }
        }

    override suspend fun setSpotifyAsk(ask: SpotifyAsk?) {
        store.edit {
            if (ask == null) {
                it.remove(PreferenceKeys.spotifyAsk)
            } else {
                it[PreferenceKeys.spotifyAsk] = "${ask.state} ${ask.verifier} ${ask.part ?: "-"} ${ask.atMs}"
            }
        }
    }

    override suspend fun clearUserData() {
        store.edit {
            it.remove(PreferenceKeys.spotifyAsk)
            it.remove(PreferenceKeys.pendingSongText)
            it.remove(PreferenceKeys.pendingSongSubject)
            it.remove(PreferenceKeys.songsAsCovers)
            it.remove(PreferenceKeys.spotifyConnected)
            it.remove(PreferenceKeys.songsWithMoments)
            it.remove(PreferenceKeys.sameSongs)
            it.remove(PreferenceKeys.feedFilters)
            it.remove(PreferenceKeys.celebratedReveals)
            it.remove(PreferenceKeys.celebratedStreakEvent)
            it.remove(PreferenceKeys.openedAnswersSet)
            it.remove(PreferenceKeys.seenGameIntros)
            it.remove(PreferenceKeys.lastSeenVersionCode)
            it.remove(PreferenceKeys.pendingInviteCode)
            it.remove(PreferenceKeys.passwordResetPending)
        }
    }
}

private val Context.floveDataStore: DataStore<Preferences> by preferencesDataStore(name = "flove_prefs")

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    @Provides
    @Singleton
    fun provideUserPreferences(
        @ApplicationContext context: Context,
    ): UserPreferences = DataStoreUserPreferences(context.floveDataStore)
}
