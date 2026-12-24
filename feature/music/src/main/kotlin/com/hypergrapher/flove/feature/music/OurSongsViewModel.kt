package com.hypergrapher.flove.feature.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.SongsRepository
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongRules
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

enum class SongFilter { All, Partner, Me }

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
    ) : ViewModel() {
        private val filter = MutableStateFlow(SongFilter.All)
        private val offline = MutableStateFlow(false)

        val state: StateFlow<OurSongsUi> =
            combine(
                songs.songs,
                people.people,
                filter,
                songs.asCovers,
                combine(songs.loaded, offline, ::Pair),
            ) { all, who, shown, covers, (loaded, failed) ->
                val zone = ZoneId.systemDefault()
                val some =
                    when (shown) {
                        SongFilter.All -> all
                        SongFilter.Partner -> all.filter { it.sharedBy != who.myId }
                        SongFilter.Me -> all.filter { it.sharedBy == who.myId }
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
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), OurSongsUi())

        fun onStart() {
            viewModelScope.launch { offline.value = songs.refresh() is Outcome.Failure }
        }

        fun show(shown: SongFilter) {
            filter.value = shown
        }

        fun switchView() {
            viewModelScope.launch { songs.setAsCovers(!state.value.asCovers) }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
