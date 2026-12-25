package com.hypergrapher.flove.core.testing

import com.hypergrapher.flove.core.datastore.PendingSong
import com.hypergrapher.flove.core.datastore.SpotifyAsk
import com.hypergrapher.flove.core.datastore.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** In-memory [UserPreferences] for tests. */
class FakeUserPreferences : UserPreferences {
    private val version = MutableStateFlow(0)
    private val intro = MutableStateFlow(false)
    private val invite = MutableStateFlow<String?>(null)

    private val celebrated = MutableStateFlow<Set<String>>(emptySet())
    override val celebratedReveals: Flow<Set<String>> = celebrated

    override suspend fun markRevealCelebrated(itemId: String) {
        celebrated.value += itemId
    }

    private val gameIntros = MutableStateFlow<Set<String>>(emptySet())
    override val seenGameIntros: Flow<Set<String>> = gameIntros

    override suspend fun markGameIntroSeen(typeKey: String) {
        gameIntros.value += typeKey
    }

    private val answersOpened = MutableStateFlow<String?>(null)
    override val openedAnswersSet: Flow<String?> = answersOpened

    override suspend fun setOpenedAnswersSet(setId: String) {
        answersOpened.value = setId
    }

    private val streakCelebrated = MutableStateFlow<String?>(null)
    override val celebratedStreakEvent: Flow<String?> = streakCelebrated

    override suspend fun setCelebratedStreakEvent(eventId: String) {
        streakCelebrated.value = eventId
    }

    private val owner = MutableStateFlow<String?>(null)
    override val cacheOwner: Flow<String?> = owner

    override suspend fun setCacheOwner(userId: String) {
        owner.value = userId
    }

    private val filters = MutableStateFlow<String?>(null)
    override val feedFilters: Flow<String?> = filters

    override suspend fun setFeedFilters(json: String) {
        filters.value = json
    }

    private val resetPending = MutableStateFlow(false)
    override val passwordResetPending: Flow<Boolean> = resetPending

    override suspend fun setPasswordResetPending(pending: Boolean) {
        resetPending.value = pending
    }

    override val lastSeenVersionCode: Flow<Int> = version
    override val introSeen: Flow<Boolean> = intro
    override val pendingInviteCode: Flow<String?> = invite

    override suspend fun setLastSeenVersionCode(code: Int) {
        version.value = code
    }

    override suspend fun setIntroSeen(seen: Boolean) {
        intro.value = seen
    }

    override suspend fun setPendingInviteCode(code: String?) {
        invite.value = code
    }

    override val widgetsPlaced = MutableStateFlow(false)

    override suspend fun setWidgetsPlaced(placed: Boolean) {
        widgetsPlaced.value = placed
    }

    override val pendingSong = MutableStateFlow<PendingSong?>(null)

    override suspend fun setPendingSong(song: PendingSong?) {
        pendingSong.value = song
    }

    override val spotifyConnected = MutableStateFlow(false)

    override suspend fun setSpotifyConnected(connected: Boolean) {
        spotifyConnected.value = connected
    }

    override val songsWithMoments = MutableStateFlow(false)

    override suspend fun setSongsWithMoments(play: Boolean) {
        songsWithMoments.value = play
    }

    override val sameSongs = MutableStateFlow(emptyMap<String, Boolean>())

    override suspend fun setSameSong(
        pair: String,
        same: Boolean,
    ) {
        sameSongs.value += pair to same
    }

    override val spotifyAsk = MutableStateFlow<SpotifyAsk?>(null)

    override suspend fun setSpotifyAsk(ask: SpotifyAsk?) {
        spotifyAsk.value = ask
    }

    override val songsAsCovers = MutableStateFlow(false)

    override suspend fun setSongsAsCovers(covers: Boolean) {
        songsAsCovers.value = covers
    }

    override suspend fun clearUserData() {
        pendingSong.value = null
        spotifyAsk.value = null
        songsAsCovers.value = false
        spotifyConnected.value = false
        songsWithMoments.value = false
        sameSongs.value = emptyMap()
        answersOpened.value = null
        version.value = 0
        invite.value = null
        celebrated.value = emptySet()
        streakCelebrated.value = null
        gameIntros.value = emptySet()
        filters.value = null
        resetPending.value = false
    }
}

/** A phone with a settable language and time zone. */
class FakeDeviceSettings(
    override var language: String = "en",
    override var timezoneId: String = "Europe/Berlin",
) : com.hypergrapher.flove.core.data.DeviceSettings
