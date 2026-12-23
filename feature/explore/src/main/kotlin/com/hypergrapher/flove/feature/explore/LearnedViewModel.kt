package com.hypergrapher.flove.feature.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.ExtrasRepository
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.data.GamesRepository
import com.hypergrapher.flove.core.model.games.BucketWish
import com.hypergrapher.flove.core.model.games.Experiment
import com.hypergrapher.flove.core.model.games.ExperimentWish
import com.hypergrapher.flove.core.model.games.ExtrasState
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.games.LearnedSummary
import com.hypergrapher.flove.core.ui.games.partner
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LearnedUiState(
    val people: GamePeople = GamePeople(),
    /** Null until it was fetched once on this phone. */
    val learned: LearnedSummary? = null,
    /** Knows which wishes are planned, on the bucket list or done. */
    val extras: ExtrasState? = null,
    val failed: Boolean = false,
    /** The two wishes are offered again. */
    val choosing: Boolean = false,
    val busy: Boolean = false,
    val notice: ExploreNotice? = null,
)

/** What we've learned (docs/design/13-explore-games.md §10). */
@HiltViewModel
class LearnedViewModel
    @Inject
    constructor(
        private val games: GamesRepository,
        private val extras: ExtrasRepository,
        people: GamePeopleSource,
    ) : ViewModel() {
        private val page = MutableStateFlow(LearnedUiState())

        val state: StateFlow<LearnedUiState> =
            combine(page, people.people, games.learned, extras.state) { p, who, learned, more ->
                p.copy(people = who, learned = learned, extras = more, failed = p.failed && learned == null)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LearnedUiState())

        /** Runs while the screen is on: what the partner changes shows up here. */
        suspend fun whileOnScreen() {
            onRetry()
            games.watchingLearned { awaitCancellation() }
        }

        fun onRetry() {
            viewModelScope.launch {
                page.update { it.copy(failed = false) }
                launch { extras.refresh() }
                val result = games.refreshLearned()
                page.update { it.copy(failed = result is Outcome.Failure) }
            }
        }

        fun onChoose(open: Boolean) = page.update { it.copy(choosing = open) }

        fun onNoticeShown() = page.update { it.copy(notice = null) }

        /** "Did we try it this week?" Either of us answers for both. */
        fun onStatus(status: String) = withExperiment { games.setExperimentStatus(it, status) }

        /** Tries the other wish for a week, or the same one again. */
        fun onPick(wish: ExperimentWish) = withExperiment { games.startExperiment(it.roundId, wish.user) }

        fun onBucket(wish: BucketWish) {
            viewModelScope.launch {
                val result = extras.addToBucket(wish.title, wish.source, wish.key)
                if (result is Outcome.Failure) page.update { it.copy(notice = changeNotice(result.error)) }
            }
        }

        private fun changeNotice(error: FloveError): ExploreNotice =
            if (error == FloveError.Network) ExploreNotice.OfflineChange else ExploreNotice.Failed

        private fun withExperiment(change: suspend (Experiment) -> Outcome<Unit>) {
            val experiment = state.value.learned?.experiment ?: return
            if (page.value.busy) return
            page.update { it.copy(busy = true) }
            viewModelScope.launch {
                val result = change(experiment)
                val notice = (result as? Outcome.Failure)?.let { changeNotice(it.error) }
                page.update { it.copy(busy = false, choosing = false, notice = notice) }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
