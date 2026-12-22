package com.hypergrapher.flove.feature.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.data.GamesRepository
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.games.GameStory
import com.hypergrapher.flove.core.model.games.GameTimeline
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.RoundCard
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryUiState(
    val people: GamePeople = GamePeople(),
    val filter: GameType? = null,
    val open: List<RoundCard> = emptyList(),
    /** Finished rounds, newest first, as far as they were loaded. */
    val rounds: List<RoundCard> = emptyList(),
    /** Older rounds that need Premium. */
    val hidden: Int = 0,
    val story: GameStory = GameStory(),
    val loading: Boolean = true,
    val failed: Boolean = false,
    val more: Boolean = false,
    /** The charts over all our rounds; null for a free couple. */
    val timeline: GameTimeline? = null,
)

/** Our games (docs/design/13-explore-games.md §10), also the "Your rounds" of a type page. */
@HiltViewModel(assistedFactory = HistoryViewModel.Factory::class)
class HistoryViewModel
    @AssistedInject
    constructor(
        @Assisted private val type: GameType?,
        private val games: GamesRepository,
        people: GamePeopleSource,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(type: GameType?): HistoryViewModel
        }

        private val list = MutableStateFlow(HistoryUiState(filter = type))
        private var loading: Job? = null

        val state: StateFlow<HistoryUiState> =
            combine(list, people.people, games.explore) { l, who, explore ->
                l.copy(
                    people = who,
                    open = explore?.open.orEmpty().filter { l.filter == null || it.type == l.filter },
                )
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                HistoryUiState(filter = type),
            )

        init {
            load(fresh = true)
            // a round finished (or an answer was deleted) while the list is open
            viewModelScope.launch {
                games.explore
                    .map { e -> e?.recent?.map { it.id to it.summary } }
                    .distinctUntilChanged()
                    .drop(1)
                    .collect { load(fresh = true) }
            }
        }

        fun onFilter(filter: GameType?) {
            if (filter == list.value.filter) return
            list.update { it.copy(filter = filter, rounds = emptyList(), more = false) }
            load(fresh = true)
        }

        fun onRetry() = load(fresh = true)

        fun onMore() {
            if (loading?.isActive != true && list.value.more) load(fresh = false)
        }

        private fun load(fresh: Boolean) {
            loading?.cancel()
            loading =
                viewModelScope.launch {
                    val before: Instant? =
                        if (fresh) {
                            null
                        } else {
                            list.value.rounds
                                .lastOrNull()
                                ?.completedAt
                        }
                    list.update { it.copy(loading = true, failed = false) }
                    when (val page = games.history(before, list.value.filter?.key)) {
                        is Outcome.Success -> {
                            list.update {
                                it.copy(
                                    rounds = if (fresh) page.value.rounds else it.rounds + page.value.rounds,
                                    hidden = page.value.hidden,
                                    story = page.value.story,
                                    timeline = page.value.timeline ?: it.timeline,
                                    more = page.value.rounds.size >= PAGE,
                                    loading = false,
                                )
                            }
                        }

                        is Outcome.Failure -> {
                            list.update { it.copy(loading = false, failed = true) }
                        }
                    }
                }
        }

        private companion object {
            const val PAGE = 20
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
