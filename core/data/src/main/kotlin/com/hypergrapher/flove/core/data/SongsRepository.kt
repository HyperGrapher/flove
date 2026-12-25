package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.SongsDao
import com.hypergrapher.flove.core.database.reactionEntities
import com.hypergrapher.flove.core.database.toEntity
import com.hypergrapher.flove.core.database.toModel
import com.hypergrapher.flove.core.datastore.PendingSong
import com.hypergrapher.flove.core.datastore.UserPreferences
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.music.CurrentSong
import com.hypergrapher.flove.core.model.music.MomentSong
import com.hypergrapher.flove.core.model.music.MomentSource
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.ResolvedSong
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongRules
import com.hypergrapher.flove.core.model.music.SongSearch
import com.hypergrapher.flove.core.model.music.SongSearchState
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyVersion
import com.hypergrapher.flove.core.model.music.Track
import com.hypergrapher.flove.core.network.SongDraft
import com.hypergrapher.flove.core.network.SongsDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/** What the feed needs to know: the songs by id, and whether one that is missing was removed. */
data class SongsFeedInfo(
    val songs: Map<String, Song> = emptyMap(),
    val complete: Boolean = false,
)

/**
 * Our songs and the two Songs of the moment (docs/design/14-music.md 4). Room holds what the screens show; a refresh
 * replaces it with the server's answer. Writes go to the functions and then refresh. No title is ever logged.
 */
@Singleton
@Suppress("TooManyFunctions") // one per thing a person can do with a song
class SongsRepository
    @Inject
    constructor(
        private val source: SongsDataSource,
        private val dao: SongsDao,
        private val session: SessionRepository,
        private val preferences: UserPreferences,
        private val clock: Clock,
        private val couples: CoupleRepository,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        /** Newest first, also those that wait in a closed letter of mine. */
        val allSongs: Flow<List<Song>> =
            combine(dao.observeSongs(), preferences.sameSongs) { rows, answers ->
                rows.mapNotNull { row -> row.toModel()?.let { it.copy(track = it.track.answered(it.ref, answers)) } }
            }

        /** Our songs, newest first. */
        val songs: Flow<List<Song>> = allSongs.map { list -> list.filter { it.letterId == null } }

        /** At most one per person. */
        val moments: Flow<List<MomentSong>> =
            combine(dao.observeMoments(), preferences.sameSongs) { rows, answers ->
                rows.mapNotNull { row -> row.toModel()?.let { it.copy(track = it.track.answered(it.ref, answers)) } }
            }

        private val loadedState = MutableStateFlow(false)

        /** True once the list was fetched; before that the screens show a placeholder, not "empty". */
        val loaded: StateFlow<Boolean> = loadedState.asStateFlow()

        private val completeState = MutableStateFlow(false)

        val feedInfo: Flow<SongsFeedInfo> =
            combine(songs, completeState) { list, complete -> SongsFeedInfo(list.associateBy { it.id }, complete) }
                .distinctUntilChanged()

        val asCovers: Flow<Boolean> = preferences.songsAsCovers

        /** A song shared to Flove while there was nobody to share it with. */
        val pending: Flow<PendingSong?> = preferences.pendingSong

        // One refresh at a time; a call that arrives meanwhile waits for the next run, which covers every call made by
        // then (like the memories).
        private val refreshLock = Mutex()
        private val requests = AtomicLong(0)
        private var served = 0L
        private var lastResult: Outcome<Unit> = Outcome.Success(Unit)

        init {
            scope.launch {
                session.state
                    .map { (it as? SessionState.SignedIn)?.userId }
                    .distinctUntilChanged()
                    .collect {
                        loadedState.value = false
                        completeState.value = false
                    }
            }
        }

        private fun me(): String? = (session.state.value as? SessionState.SignedIn)?.userId

        suspend fun refresh(): Outcome<Unit> {
            val ticket = requests.incrementAndGet()
            return refreshLock.withLock {
                if (served >= ticket) {
                    lastResult
                } else {
                    served = requests.get()
                    refreshOnce().also { lastResult = it }
                }
            }
        }

        private suspend fun refreshOnce(): Outcome<Unit> {
            val user = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            val fetched =
                runCatchingFlove {
                    coroutineScope {
                        val moments = async { source.moments() }
                        val (songs, complete) = fetchSongs()
                        Fetched(songs, moments.await(), complete)
                    }
                }
            return when (fetched) {
                is Outcome.Failure -> Outcome.Failure(fetched.error)
                is Outcome.Success -> store(user, fetched.value)
            }
        }

        private class Fetched(
            val songs: List<Song>,
            val moments: List<MomentSong>,
            val complete: Boolean,
        )

        /** Every page of the list, up to [MAX_PAGES]; the flag says whether that was all of it. */
        private suspend fun fetchSongs(): Pair<List<Song>, Boolean> {
            val all = mutableListOf<Song>()
            repeat(MAX_PAGES) {
                val page = source.list(before = all.lastOrNull()?.createdAt)
                all += page
                if (page.size < SongsDataSource.SONG_PAGE_SIZE) return all to true
            }
            return all to false
        }

        private suspend fun store(
            user: String,
            fetched: Fetched,
        ): Outcome<Unit> {
            val tracks =
                (fetched.songs + fetched.moments)
                    .mapNotNull { song -> song.track?.toEntity(song.ref) }
                    .distinctBy { it.trackKey }
            val written =
                dao.replaceAllIf(
                    stillCurrent = { me() == user },
                    songs = fetched.songs.map { it.toEntity() },
                    reactions = fetched.songs.flatMap { it.reactionEntities() },
                    moments = fetched.moments.map { it.toEntity() },
                    tracks = tracks,
                )
            if (!written) return Outcome.Failure(FloveError.Unauthorized)
            loadedState.value = true
            completeState.value = fetched.complete
            return Outcome.Success(Unit)
        }

        /** What a shared text points at; the server also keeps the name and cover for both of us. */
        suspend fun resolve(text: String): Outcome<ResolvedSong> = runCatchingFlove { source.resolve(text) }

        /** Somebody opened [song]: its name and cover are looked up again when they are missing or old. */
        suspend fun freshen(song: Song) {
            if (!SongRules.stale(song.track, clock.now())) return
            val answer = resolve(song.ref.url)
            if (answer is Outcome.Success && answer.value.track != null) refresh()
        }

        suspend fun share(
            song: SongDraft,
            today: Boolean,
        ): Outcome<String> =
            write { source.share(song, today) }.also { if (it is Outcome.Success) matchLater(song.ref) }

        private val partsState = MutableStateFlow<Set<String>>(emptySet())

        /** Which parts of the music have their key and are switched on; empty until the server was asked. */
        val parts: StateFlow<Set<String>> = partsState.asStateFlow()

        suspend fun refreshParts() {
            (runCatchingFlove { source.parts() } as? Outcome.Success)?.let { partsState.value = it.value }
        }

        /** Songs called [query]; each service answers for itself. */
        suspend fun search(
            query: String,
            service: SongService,
            offset: Int = 0,
        ): SongSearch =
            when (val found = runCatchingFlove { source.search(query, service, offset) }) {
                is Outcome.Success -> found.value
                is Outcome.Failure -> SongSearch(SongSearchState.Unavailable)
            }

        /** The other phone may want to play it in Spotify, so its version there is looked for right away. */
        private fun matchLater(ref: SongRef) {
            if (ref.service == SongService.YouTube) scope.launch { match(ref) }
        }

        private suspend fun match(ref: SongRef): Outcome<SpotifyVersion?> = write { source.match(ref.id) }

        /** [song] with its Spotify version, looked for now if nobody did lately. */
        suspend fun withSpotify(song: PlayableSong): PlayableSong {
            if (!SongRules.unmatched(song, clock.now())) return song
            val found = match(song.ref)
            if (found !is Outcome.Success) return song
            val track = song.track ?: Track(song.title.orEmpty())
            val named = track.copy(spotify = found.value, matchedAt = clock.now())
            return song.copy(track = named.answered(song.ref, preferences.sameSongs.first()))
        }

        /** The answer to "Is this the same song?"; this phone doesn't ask again. */
        suspend fun setSame(
            song: PlayableSong,
            same: Boolean,
        ) {
            val version = song.track?.spotify ?: return
            preferences.setSameSong("${song.ref.id}:${version.id}", same)
        }

        /** Either of us chooses "Our song"; null takes it off. */
        suspend fun setOurSong(songId: String?): Outcome<Unit> =
            write { source.setOurSong(songId) }.also { if (it is Outcome.Success) couples.refresh() }

        val playWithMoments: Flow<Boolean> = preferences.songsWithMoments

        suspend fun setPlayWithMoments(play: Boolean) = preferences.setSongsWithMoments(play)

        suspend fun edit(
            songId: String,
            title: String?,
            artist: String?,
            note: String?,
        ): Outcome<Unit> = write { source.edit(songId, title, artist, note) }

        suspend fun delete(songId: String): Outcome<Unit> = write { source.delete(songId) }

        suspend fun react(
            songId: String,
            reaction: SongReaction?,
        ): Outcome<Unit> = write { source.react(songId, reaction) }

        suspend fun setMoment(
            song: SongDraft,
            source: MomentSource,
        ): Outcome<Unit> =
            write { this.source.setMoment(song, source) }.also { if (it is Outcome.Success) matchLater(song.ref) }

        /**
         * One tap on "Add current Spotify song". The server looks the song up; what this phone's Spotify calls it is
         * sent as own words only when nobody else knows its name.
         */
        suspend fun addCurrent(song: CurrentSong): Outcome<Unit> {
            val known = (resolve(song.ref.url) as? Outcome.Success)?.value?.track != null
            val draft =
                if (known) {
                    SongDraft(song.ref)
                } else {
                    SongDraft(song.ref, song.title.take(SongRules.TITLE_MAX), song.artist?.take(SongRules.TITLE_MAX))
                }
            return setMoment(draft, MomentSource.SpotifyNow)
        }

        /** Undo: [previous] is back with its own time, or nothing is up when there was nothing. */
        suspend fun restoreMoment(previous: MomentSong?): Outcome<Unit> =
            if (previous == null) {
                clearMoment()
            } else {
                write { source.setMoment(previous.asDraft(), previous.source, previous.setAt) }
            }

        suspend fun clearMoment(): Outcome<Unit> = write { source.clearMoment() }

        suspend fun keepMoment(userId: String): Outcome<Unit> = write { source.keepMoment(userId) }

        /** Tells the couple whether my Spotify can start a chosen song; null when it is disconnected. */
        suspend fun setMusicAbility(canPlay: Boolean?): Outcome<Unit> =
            runCatchingFlove { source.setMusicAbility(canPlay) }

        suspend fun setAsCovers(covers: Boolean) = preferences.setSongsAsCovers(covers)

        suspend fun setPending(song: PendingSong?) = preferences.setPendingSong(song)

        private suspend fun <T> write(call: suspend () -> T): Outcome<T> {
            val result = runCatchingFlove { call() }
            if (result is Outcome.Success) refresh()
            return result
        }

        companion object {
            const val SPOTIFY_SEARCH = "spotify_search"
            const val YOUTUBE_SEARCH = "youtube_search"

            /** 2,000 songs; beyond that the oldest are not on the phone. */
            private const val MAX_PAGES = 10
        }
    }

/** My own answer about the Spotify version: yes makes it certain, no takes it away. */
private fun Track?.answered(
    ref: SongRef,
    answers: Map<String, Boolean>,
): Track? {
    val version = this?.spotify ?: return this
    return when (answers["${ref.id}:${version.id}"]) {
        true -> copy(spotify = version.copy(sure = true))
        false -> copy(spotify = null)
        null -> this
    }
}

fun MomentSong.asDraft() = SongDraft(ref, ownTitle, ownArtist, note)

/** A song was shared or reacted to: the list is fetched again. */
@Singleton
class SongsSyncAction
    @Inject
    constructor(
        private val songs: SongsRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) {
            songs.refresh()
        }
    }

/** A song changed or went away, or somebody chose "Our song": that one stands with the couple. */
@Singleton
class SongsAndCoupleSyncAction
    @Inject
    constructor(
        private val songs: SongsRepository,
        private val rounds: RoundsRepository,
        private val couples: CoupleRepository,
        private val accounts: SpotifyAccountRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) {
            couples.refresh()
            songs.refresh()
            // so does a partner who shows or hides what they listen to
            accounts.refresh()
            // a hum that was taken back says it with this event too
            rounds.refresh()
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class SongsSyncModule {
    @Binds
    @IntoMap
    @StringKey("song_shared")
    abstract fun shared(impl: SongsSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("song_reacted")
    abstract fun reacted(impl: SongsSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("songs_changed")
    abstract fun changed(impl: SongsAndCoupleSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("our_song_set")
    abstract fun ourSong(impl: SongsAndCoupleSyncAction): SyncAction
}
