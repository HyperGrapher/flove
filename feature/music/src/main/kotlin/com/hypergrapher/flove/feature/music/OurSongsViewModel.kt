package com.hypergrapher.flove.feature.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.HumPlayback
import com.hypergrapher.flove.core.data.HumPlayer
import com.hypergrapher.flove.core.data.SongsRepository
import com.hypergrapher.flove.core.data.SpotifyAccountRepository
import com.hypergrapher.flove.core.model.music.CommonSongs
import com.hypergrapher.flove.core.model.music.MusicAccount
import com.hypergrapher.flove.core.model.music.OurPlaylist
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongRules
import com.hypergrapher.flove.core.model.music.SongService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

enum class SongFilter { All, Partner, Me, Hums }

data class OurSongsUi(
    /** False until the list was fetched once, so nothing says "no songs" too early. */
    val loaded: Boolean = false,
    val offline: Boolean = false,
    val people: SongPeople = SongPeople(),
    val filter: SongFilter = SongFilter.All,
    val asCovers: Boolean = false,
    val count: Int = 0,
    val since: YearMonth? = null,
    val months: List<Pair<YearMonth, List<Song>>> = emptyList(),
    val now: Instant = Instant.EPOCH,
    /** There is a hum among them, so the chip has something to show. */
    val hasHums: Boolean = false,
    val humming: HumPlayback = HumPlayback(),
    /** What we both play in Spotify, when both of us share it (M21F). */
    val common: CommonSongs? = null,
    /** Our songs in my own Spotify. */
    val playlist: OurPlaylist? = null,
) {
    val empty: Boolean get() = loaded && count == 0
}

@HiltViewModel
class OurSongsViewModel
    @Inject
    constructor(
        private val songs: SongsRepository,
        people: SongPeopleSource,
        private val clock: Clock,
        private val hums: HumPlayer,
        private val accounts: SpotifyAccountRepository,
    ) : ViewModel() {
        private data class Around(
            val loaded: Boolean,
            val offline: Boolean,
            val humming: HumPlayback,
            val common: CommonSongs?,
            val account: MusicAccount?,
        )

        private val filter = MutableStateFlow(SongFilter.All)
        private val offline = MutableStateFlow(false)

        val state: StateFlow<OurSongsUi> =
            combine(
                songs.songs,
                people.people,
                filter,
                songs.asCovers,
                combine(songs.loaded, offline, hums.state, accounts.common, accounts.account, ::Around),
            ) { all, who, shown, covers, around ->
                val zone = ZoneId.systemDefault()
                val some =
                    when (shown) {
                        SongFilter.All -> all
                        SongFilter.Partner -> all.filter { it.sharedBy != who.myId }
                        SongFilter.Me -> all.filter { it.sharedBy == who.myId }
                        SongFilter.Hums -> all.filter { it.ref.service == SongService.Hum }
                    }
                OurSongsUi(
                    loaded = around.loaded || all.isNotEmpty(),
                    offline = around.offline,
                    people = who,
                    filter = shown,
                    asCovers = covers,
                    count = all.size,
                    since = all.minOfOrNull { it.createdAt }?.let { YearMonth.from(it.atZone(zone)) },
                    months = SongRules.byMonth(some, zone),
                    now = clock.now(),
                    hasHums = all.any { it.ref.service == SongService.Hum },
                    humming = around.humming,
                    common = around.common?.takeIf { !it.empty },
                    playlist = around.account?.playlist,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), OurSongsUi())

        fun onStart() {
            viewModelScope.launch { offline.value = songs.refresh() is Outcome.Failure }
            viewModelScope.launch {
                accounts.refresh()
                accounts.refreshCommon()
            }
        }

        fun show(shown: SongFilter) {
            filter.value = shown
        }

        /** Plays or stops the voice of a kept hum. */
        fun listen(song: Song) {
            song.hum?.let { hums.toggle(song.id, it.path) }
        }

        fun onStop() = hums.stop()

        fun switchView() {
            viewModelScope.launch { songs.setAsCovers(!state.value.asCovers) }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
