package com.hypergrapher.flove.feature.questions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.HISTORY_PAGE
import com.hypergrapher.flove.core.data.PremiumRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.QuestionsRepository
import com.hypergrapher.flove.core.model.HistoryDay
import com.hypergrapher.flove.core.model.PremiumState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STOP_TIMEOUT_MS = 5_000L

data class QuestionHistoryUiState(
    val premium: PremiumState = PremiumState.Free,
    val partnerName: String = "",
    val days: List<HistoryDay> = emptyList(),
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    /** The last page was full, so older days may exist. */
    val canLoadMore: Boolean = false,
    val error: FloveError? = null,
)

@HiltViewModel
class QuestionHistoryViewModel
    @Inject
    constructor(
        private val questions: QuestionsRepository,
        premium: PremiumRepository,
        profiles: ProfileRepository,
    ) : ViewModel() {
        private data class Local(
            val days: List<HistoryDay> = emptyList(),
            val loading: Boolean = true,
            val loadingMore: Boolean = false,
            val canLoadMore: Boolean = false,
            val error: FloveError? = null,
        )

        private val local = MutableStateFlow(Local())

        val state: StateFlow<QuestionHistoryUiState> =
            combine(premium.state, profiles.observePartner(), local) { state, partner, local ->
                QuestionHistoryUiState(
                    state,
                    partner?.displayName.orEmpty(),
                    local.days,
                    local.loading,
                    local.loadingMore,
                    local.canLoadMore,
                    local.error,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), QuestionHistoryUiState())

        init {
            // A free couple never asks the server; when premium turns on (or off) the screen follows.
            viewModelScope.launch {
                premium.state.map { it.isPremium }.distinctUntilChanged().collect { isPremium ->
                    if (isPremium) refresh() else local.value = Local(loading = false)
                }
            }
        }

        /** M16: only one load runs at a time, so a refresh and a "load more" can't duplicate days. */
        private var loadJob: Job? = null

        fun refresh() {
            loadJob?.cancel()
            loadJob =
                viewModelScope.launch {
                    local.update { it.copy(loading = it.days.isEmpty(), error = null) }
                    when (val result = questions.history()) {
                        is Outcome.Success -> {
                            local.value =
                                Local(result.value, loading = false, canLoadMore = result.value.size >= HISTORY_PAGE)
                        }

                        is Outcome.Failure -> {
                            local.update { it.copy(loading = false, error = result.error) }
                        }
                    }
                }
        }

        fun loadMore() {
            val current = local.value
            if (current.loadingMore || !current.canLoadMore) return
            val last = current.days.lastOrNull()?.day ?: return
            if (loadJob?.isActive == true) return
            local.update { it.copy(loadingMore = true) }
            loadJob =
                viewModelScope.launch {
                    when (val result = questions.history(beforeDay = last)) {
                        is Outcome.Success -> {
                            local.update {
                                it.copy(
                                    days = (it.days + result.value).distinctBy { day -> day.day },
                                    loadingMore = false,
                                    canLoadMore = result.value.size >= HISTORY_PAGE,
                                )
                            }
                        }

                        is Outcome.Failure -> {
                            local.update { it.copy(loadingMore = false, error = result.error) }
                        }
                    }
                }
        }
    }
