package com.hypergrapher.flove.feature.songgames

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.data.HumUploads
import com.hypergrapher.flove.core.data.PendingHum
import com.hypergrapher.flove.core.data.RoundsRepository
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.HumWeek
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HumUi(
    val people: GamePeople = GamePeople(),
    /** Null until the rounds were fetched once on this phone. */
    val week: HumWeek? = null,
    /** Newest first. */
    val rounds: List<GuessRound> = emptyList(),
    /** Hums that are still on this phone. */
    val pending: List<PendingHum> = emptyList(),
    val offline: Boolean = false,
) {
    /** What waits for me, the oldest first. */
    val waiting: List<GuessRound> get() = rounds.filter { it.waitsFor(people.myId) }.reversed()
    val others: List<GuessRound> get() = rounds.filterNot { it.waitsFor(people.myId) }

    /** This week's hums are used up, counting those that are on their way. */
    val full: Boolean get() = week?.limit?.let { week.used + pending.size >= it } == true
}

@HiltViewModel
class HumViewModel
    @Inject
    constructor(
        private val rounds: RoundsRepository,
        private val uploads: HumUploads,
        people: GamePeopleSource,
    ) : ViewModel() {
        private val offline = MutableStateFlow(false)

        val state: StateFlow<HumUi> =
            combine(rounds.list, uploads.pending, people.people, offline) { list, pending, who, failed ->
                HumUi(
                    people = who,
                    week = list?.week,
                    rounds = list?.rounds.orEmpty().filter { it.kind == GuessRound.KIND_HUM },
                    // a hum the server has already is a round, even while its worker is still tidying up
                    pending = pending.filter { hum -> list?.rounds.orEmpty().none { it.id == hum.draft.id } },
                    offline = failed && list == null,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HumUi())

        /** The same for "Guess the song" (M21E), which has no limit and nothing to upload. */
        val clips: StateFlow<HumUi> =
            combine(rounds.list, people.people, offline) { list, who, failed ->
                HumUi(
                    people = who,
                    rounds = list?.rounds.orEmpty().filter { it.isClip },
                    offline = failed && list == null,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HumUi())

        fun onStart() {
            viewModelScope.launch { offline.value = rounds.refresh() is Outcome.Failure }
        }

        fun retry(id: String) {
            viewModelScope.launch { uploads.retry(id) }
        }

        fun discard(id: String) {
            viewModelScope.launch { uploads.discard(id) }
        }
    }

internal const val STOP_TIMEOUT_MS = 5_000L
