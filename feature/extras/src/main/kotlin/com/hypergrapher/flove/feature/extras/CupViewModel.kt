package com.hypergrapher.flove.feature.extras

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.ExtrasRepository
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.model.games.CupState
import com.hypergrapher.flove.core.model.games.CupWay
import com.hypergrapher.flove.core.model.games.GamePeople
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CupUiState(
    val people: GamePeople = GamePeople(),
    /** Null until the state was fetched once on this phone. */
    val ways: List<CupWay>? = null,
    val cup: CupState = CupState(),
    val scores: Map<String, Int> = emptyMap(),
    /** Rating the ways: the first time, or again. */
    val rating: Boolean = false,
    val failed: Boolean = false,
    val busy: Boolean = false,
    val notice: ExtrasNotice? = null,
) {
    val rated: Int get() = ways.orEmpty().count { it.key in scores }
    val complete: Boolean get() = !ways.isNullOrEmpty() && rated == ways.size

    fun way(key: String): CupWay? = ways?.firstOrNull { it.key == key }
}

/** What fills your cup (docs/design/13-explore-games.md §9, D-G05): a snapshot, never a type. */
@HiltViewModel
class CupViewModel
    @Inject
    constructor(
        private val saved: SavedStateHandle,
        private val extras: ExtrasRepository,
        people: GamePeopleSource,
    ) : ViewModel() {
        private val local =
            MutableStateFlow(
                CupUiState(
                    scores = saved.get<HashMap<String, Int>>(SCORES).orEmpty(),
                    rating = saved[RATING] ?: false,
                ),
            )

        val state: StateFlow<CupUiState> =
            combine(local, people.people, extras.state) { l, who, stored ->
                l.copy(
                    people = who,
                    ways = stored?.ways?.takeIf { it.isNotEmpty() },
                    cup = stored?.cup ?: CupState(),
                    // the sheet stays until the save is over: its end would close one that was opened again
                    rating = l.rating || l.busy || stored?.cup?.mine == null,
                    failed = l.failed && stored == null,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), CupUiState())

        suspend fun whileOnScreen() = onRetry()

        fun onRetry() {
            viewModelScope.launch {
                local.update { it.copy(failed = false) }
                val result = extras.refresh()
                local.update { it.copy(failed = result is Outcome.Failure) }
            }
        }

        fun onRate(
            way: String,
            value: Int,
        ) {
            local.update { it.copy(scores = it.scores + (way to value)) }
            saved[SCORES] = HashMap(local.value.scores)
        }

        /** Again, from an empty sheet: last time's hearts would only be repeated. */
        fun onRetake() = rating(true)

        /** Back to the cups without a new snapshot. */
        fun onCancel() = rating(false)

        private fun rating(on: Boolean) {
            local.update { it.copy(rating = on, scores = emptyMap()) }
            saved[RATING] = on
            saved[SCORES] = HashMap<String, Int>()
        }

        fun onSave() {
            if (!state.value.complete || local.value.busy) return
            local.update { it.copy(busy = true) }
            viewModelScope.launch {
                when (val result = extras.saveCup(local.value.scores)) {
                    is Outcome.Success -> rating(false)
                    is Outcome.Failure -> local.update { it.copy(notice = result.error.notice()) }
                }
                local.update { it.copy(busy = false) }
            }
        }

        fun onNoticeShown() = local.update { it.copy(notice = null) }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
            const val SCORES = "scores"
            const val RATING = "rating"
        }
    }
