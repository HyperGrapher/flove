package com.hypergrapher.flove.feature.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.FeedRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.model.feed.FeedBuilder
import com.hypergrapher.flove.core.model.feed.FeedChip
import com.hypergrapher.flove.core.model.feed.FeedDaySection
import com.hypergrapher.flove.core.model.feed.FeedFilters
import com.hypergrapher.flove.core.model.feed.FeedItem
import com.hypergrapher.flove.core.model.feed.FeedRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class FeedUiState(
    val loaded: Boolean = false,
    val sections: List<FeedDaySection> = emptyList(),
    val filters: FeedFilters = FeedFilters(),
    val needsYouCount: Int = 0,
    val unreadCount: Int = 0,
    /** True once the feed has any event at all; tells "no events" from "filters hide everything". */
    val hasEvents: Boolean = false,
    val me: String = "",
    val partnerName: String = "",
    val today: LocalDate = LocalDate.now(),
)

private data class Who(
    val me: String,
    val partnerName: String,
    val coupleId: String,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FeedViewModel
    @Inject
    constructor(
        private val feed: FeedRepository,
        private val profiles: ProfileRepository,
        couples: CoupleRepository,
        private val clock: Clock,
    ) : ViewModel() {
        private val filters = MutableStateFlow(FeedFilters())

        private val who: Flow<Who?> =
            combine(profiles.observeMe(), profiles.observePartner(), couples.observe()) { me, partner, couple ->
                val meId = me?.id
                val coupleId = couple?.couple?.id
                if (meId == null || coupleId == null) {
                    null
                } else {
                    Who(meId, partner?.displayName.orEmpty(), coupleId)
                }
            }

        val state: StateFlow<FeedUiState> =
            who
                .flatMapLatest { w ->
                    if (w == null) {
                        flowOf(FeedUiState())
                    } else {
                        combine(feed.observeItems(w.me, w.coupleId), filters) { items, f -> build(w, items, f) }
                    }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), FeedUiState())

        private val coupleId: Flow<String> = who.filterNotNull().map { it.coupleId }

        init {
            viewModelScope.launch {
                // Pulls the newest events once per open; the cache answers in the meantime.
                feed.refreshLatest(coupleId.first())
            }
        }

        private fun build(
            w: Who,
            items: List<FeedItem>,
            f: FeedFilters,
        ): FeedUiState {
            val today = clock.now().atZone(ZoneId.systemDefault()).toLocalDate()
            val visible = FeedBuilder.filter(items, f, w.me, today)
            return FeedUiState(
                loaded = true,
                sections = FeedBuilder.days(FeedBuilder.rows(visible)),
                filters = f,
                needsYouCount = FeedBuilder.needsYouCount(items),
                unreadCount = FeedBuilder.unreadCount(items),
                hasEvents = items.isNotEmpty(),
                me = w.me,
                partnerName = w.partnerName,
                today = today,
            )
        }

        fun selectChip(chip: FeedChip) {
            filters.update { it.copy(chip = chip) }
        }

        fun toggleIncludeMine() {
            filters.update { it.copy(includeMine = !it.includeMine) }
        }

        fun clearFilters() {
            filters.update { FeedFilters() }
        }

        /** Opening a row marks it read on this phone. */
        fun open(row: FeedRow) {
            viewModelScope.launch { feed.markRead(row.eventIds) }
        }

        fun markAllRead() {
            viewModelScope.launch {
                feed.markAllRead(coupleId.first())
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
