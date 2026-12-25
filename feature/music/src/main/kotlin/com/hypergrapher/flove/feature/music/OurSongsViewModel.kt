package com.hypergrapher.flove.feature.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.HumPlayback
import com.hypergrapher.flove.core.data.HumPlayer
import com.hypergrapher.flove.core.data.SongsRepository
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
    ) : ViewModel() {
        private val filter = MutableStateFlow(SongFilter.All)
        private val offline = MutableStateFlow(false)

        val state: StateFlow<OurSongsUi> =
            combine(
                songs.songs,
                people.people,
                filter,
                songs.asCovers,
                combine(songs.loaded, offline, hums.state, ::Triple),
            ) { all, who, shown, covers, (loaded, failed, humming) ->
                val zone = ZoneId.systemDefault()
                val some =
                    when (shown) {
                        SongFilter.All -> all
                        SongFilter.Partner -> all.filter { it.sharedBy != who.myId }
                        SongFilter.Me -> all.filter { it.sharedBy == who.myId }
                        SongFilter.Hums -> all.filter { it.ref.service == SongService.Hum }
                    }
                OurSongsUi(
                    loaded = loaded || all.isNotEmpty(),
                    offline = failed,
                    people = who,
                    filter = shown,
                    asCovers = covers,
                    count = all.size,
                    since = all.minOfOrNull { it.createdAt }?.let { YearMonth.from(it.atZone(zone)) },
                    months = SongRules.byMonth(some, zone),
                    now = clock.now(),
                    hasHums = all.any { it.ref.service == SongService.Hum },
                    humming = humming,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), OurSongsUi())

        fun onStart() {
            viewModelScope.launch { offline.value = songs.refresh() is Outcome.Failure }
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
