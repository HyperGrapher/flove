package com.hypergrapher.flove.feature.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.CurrentSongSource
import com.hypergrapher.flove.core.data.SongsRepository
import com.hypergrapher.flove.core.data.SpotifyAccountRepository
import com.hypergrapher.flove.core.model.music.ChosenSong
import com.hypergrapher.flove.core.model.music.CurrentSong
import com.hypergrapher.flove.core.model.music.FoundSong
import com.hypergrapher.flove.core.model.music.NamedSong
import com.hypergrapher.flove.core.model.music.RecentSong
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongLink
import com.hypergrapher.flove.core.model.music.SongPick
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongRules
import com.hypergrapher.flove.core.model.music.SongSearch
import com.hypergrapher.flove.core.model.music.SongSearchState
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** Where the picker stands. */
enum class PickerStep { Menu, Recent, Search, Ours, Link }

/** What one service found. */
data class FoundPart(
    val loading: Boolean = false,
    val answer: SongSearch? = null,
) {
    val results: List<FoundSong> get() = answer?.results.orEmpty()
}

data class SongPickerUi(
    val step: PickerStep = PickerStep.Menu,
    val canSearch: Boolean = false,
    val canSearchYouTube: Boolean = false,
    /** What Spotify on this phone plays right now. */
    val current: CurrentSong? = null,
    /** My last plays, if I let Flove ask for them. Only I see them. */
    val recent: List<RecentSong> = emptyList(),
    val now: Instant = Instant.EPOCH,
    val query: String = "",
    val spotify: FoundPart = FoundPart(),
    /** Null until somebody asks for it. */
    val youtube: FoundPart? = null,
    /** Our songs, only those that fit [oursQuery]. */
    val ours: List<Song> = emptyList(),
    val oursCount: Int = 0,
    val oursQuery: String = "",
    /** The song that was tapped, while its name is made sure of. */
    val taking: SongRef? = null,
    val linkError: LinkError? = null,
    /** A pasted song that nobody knows the name of. */
    val unnamed: SongRef? = null,
) {
    /** Both answers are there and empty. */
    val nothing: Boolean
        get() =
            spotify.answer?.state == SongSearchState.Ok && spotify.results.isEmpty() &&
                (youtube == null || (!youtube.loading && youtube.results.isEmpty()))
}

enum class LinkError { NoSong, Offline }

/** Choosing a song for anything: the current one, a search, Our songs or a link (docs/design/14-music.md 5.4). */
@HiltViewModel
class SongPickerViewModel
    @Inject
    constructor(
        private val songs: SongsRepository,
        private val accounts: SpotifyAccountRepository,
        current: CurrentSongSource,
        private val clock: Clock,
    ) : ViewModel() {
        private val doing = MutableStateFlow(SongPickerUi())
        private var searching: Job? = null
        private var more: Job? = null

        val state: StateFlow<SongPickerUi> =
            combine(doing, songs.songs, songs.parts, current.signals) { now, all, parts, signal ->
                // a hum is a voice, not a song that can stand on a moment
                val songs = all.filter { it.ref.service != SongService.Hum }
                now.copy(
                    canSearch = SongsRepository.SPOTIFY_SEARCH in parts,
                    canSearchYouTube = SongsRepository.YOUTUBE_SEARCH in parts,
                    current = signal.current(clock.now())?.takeIf { it.playing },
                    ours = songs.filter { it.fits(now.oursQuery, it.note) },
                    oursCount = songs.size,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SongPickerUi())

        init {
            viewModelScope.launch { songs.refreshParts() }
        }

        /** The picker opened anew. */
        fun start(step: PickerStep) {
            searching?.cancel()
            more?.cancel()
            // the last answer stays until the new one is there
            doing.value = SongPickerUi(step = step, recent = doing.value.recent, now = clock.now())
            viewModelScope.launch {
                songs.refreshParts()
                accounts.refresh()
                val recent = accounts.recent().orEmpty()
                doing.update { it.copy(recent = recent, now = clock.now()) }
            }
        }

        fun go(step: PickerStep) = doing.update { it.copy(step = step, linkError = null, unnamed = null) }

        fun filterOurs(text: String) = doing.update { it.copy(oursQuery = text) }

        /** Typing: Spotify is asked once the person rests for a moment. */
        fun type(text: String) {
            val query = text.take(QUERY_MAX)
            val same = query.trim() == doing.value.query.trim()
            doing.update { it.copy(query = query) }
            if (same) return
            searching?.cancel()
            more?.cancel()
            if (query.trim().length < SongRules.SEARCH_FROM) {
                doing.update { it.copy(spotify = FoundPart(), youtube = null) }
                return
            }
            // what was found stays on screen until the new answer is there, so nothing jumps
            doing.update { it.copy(spotify = it.spotify.copy(loading = true), youtube = null) }
            searching =
                viewModelScope.launch {
                    delay(REST_MS)
                    val found = songs.search(query.trim(), SongService.Spotify)
                    doing.update { it.copy(spotify = FoundPart(answer = found)) }
                }
        }

        fun retry() {
            val query = doing.value.query
            doing.update { it.copy(query = "") }
            type(query)
        }

        /** The end of the list is near. */
        fun showMore() {
            val now = doing.value
            if (now.spotify.answer?.more != true || now.spotify.loading || more?.isActive == true) return
            more =
                viewModelScope.launch {
                    val next = songs.search(now.query.trim(), SongService.Spotify, now.spotify.results.size)
                    val known = now.spotify.results.mapTo(HashSet()) { it.ref }
                    val results = now.spotify.results + next.results.filter { it.ref !in known }
                    doing.update {
                        it.copy(spotify = FoundPart(answer = SongSearch(SongSearchState.Ok, results, next.more)))
                    }
                }
        }

        fun searchYouTube() {
            val query = doing.value.query.trim()
            if (doing.value.youtube?.loading == true || query.length < SongRules.SEARCH_FROM) return
            doing.update { it.copy(youtube = FoundPart(loading = true)) }
            viewModelScope.launch {
                val found = songs.search(query, SongService.YouTube)
                doing.update {
                    if (it.query.trim() == query) it.copy(youtube = FoundPart(answer = found)) else it
                }
            }
        }

        fun chooseOurs(
            song: Song,
            onPick: (ChosenSong) -> Unit,
        ) = onPick(song.chosenAs(SongPick.Ours(song.id)))

        fun chooseCurrent(
            song: CurrentSong,
            onPick: (ChosenSong) -> Unit,
        ) = take(song.ref, Track(song.title, song.artist), onPick)

        fun choose(
            song: FoundSong,
            onPick: (ChosenSong) -> Unit,
        ) = take(song.ref, song.track, onPick)

        /** The server learns the song now, so both phones have its name and cover; else [known] goes along. */
        private fun take(
            ref: SongRef,
            known: Track,
            onPick: (ChosenSong) -> Unit,
        ) {
            if (doing.value.taking != null) return
            doing.update { it.copy(taking = ref) }
            viewModelScope.launch {
                val track = (songs.resolve(ref.url) as? Outcome.Success)?.value?.track
                doing.update { it.copy(taking = null) }
                onPick(chosen(ref, track, known))
            }
        }

        private fun chosen(
            ref: SongRef,
            track: Track?,
            known: Track,
        ): ChosenSong {
            val title = known.title.take(SongRules.TITLE_MAX)
            val artist = known.artist?.take(SongRules.TITLE_MAX)
            val pick = if (track != null) SongPick.New(ref) else SongPick.New(ref, title, artist)
            val shown = if (track?.coverUrl != null) track else known
            return ChosenSong(
                pick,
                ref,
                track?.title ?: title,
                track?.artist ?: artist,
                shown.coverUrl,
                shown.coverWidth,
                shown.coverHeight,
            )
        }

        fun openLink(
            text: String,
            onPick: (ChosenSong) -> Unit,
        ) {
            if (doing.value.taking != null) return
            val link = SongLink.read(text)
            if (link == null) {
                doing.update { it.copy(linkError = LinkError.NoSong) }
                return
            }
            viewModelScope.launch {
                doing.update { it.copy(linkError = null, taking = (link as? SongLink.Found)?.ref ?: NOBODY) }
                val answer = songs.resolve(text)
                val found = (answer as? Outcome.Success)?.value
                val ref = found?.ref ?: (link as? SongLink.Found)?.ref
                val track = found?.track
                doing.update {
                    it.copy(
                        taking = null,
                        unnamed = ref.takeIf { track == null },
                        linkError = if (ref == null) LinkError.Offline else null,
                    )
                }
                if (ref != null && track != null) onPick(chosen(ref, track, track))
            }
        }

        /** Own words for a song without a name. */
        fun nameLink(
            title: String,
            artist: String,
            onPick: (ChosenSong) -> Unit,
        ) {
            val ref = doing.value.unnamed ?: return
            if (title.isBlank()) return
            onPick(chosen(ref, null, Track(title.trim(), artist.trim().takeIf { it.isNotEmpty() })))
        }

        private fun NamedSong.chosenAs(pick: SongPick) =
            ChosenSong(pick, ref, title, artist, track?.coverUrl, track?.coverWidth, track?.coverHeight)

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val REST_MS = 400L
            const val QUERY_MAX = 100

            /** A short link names no song before the server followed it. */
            val NOBODY = SongRef(SongService.Spotify, "")
        }
    }

/** Every word stands somewhere in the song's name, or in the line that came with it. */
internal fun NamedSong.fits(
    query: String,
    note: String? = null,
): Boolean {
    val words = query.trim().split(' ').filter { it.isNotEmpty() }
    val text = listOfNotNull(title, artist, note).joinToString(" ")
    return words.all { text.contains(it, ignoreCase = true) }
}
