package com.hypergrapher.flove.feature.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.FeedFiltersRepository
import com.hypergrapher.flove.core.data.FeedRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.feed.FeedBuilder
import com.hypergrapher.flove.core.model.feed.FeedChip
import com.hypergrapher.flove.core.model.feed.FeedDaySection
import com.hypergrapher.flove.core.model.feed.FeedFilters
import com.hypergrapher.flove.core.model.feed.FeedItem
import com.hypergrapher.flove.core.model.feed.FeedRange
import com.hypergrapher.flove.core.model.feed.FeedRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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
        private val filterStore: FeedFiltersRepository,
    ) : ViewModel() {
        /** The stored filters; the list updates as soon as a change is saved. */
        private val filters: StateFlow<FeedFilters> =
            filterStore.filters.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), FeedFilters())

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

        fun selectChip(chip: FeedChip) = save(filters.value.copy(chip = chip))

        fun toggleIncludeMine() = save(filters.value.copy(includeMine = !filters.value.includeMine))

        /** The empty state's "Clear filters": everything back to the defaults. */
        fun clearFilters() = save(FeedFilters())

        /** The sheet's "Clear": activities and time range; the chip and "Include mine" stay. */
        fun clearSheet() = save(filters.value.cleared())

        fun toggleActivity(activity: ActivityType) {
            val current = filters.value.activities
            save(filters.value.copy(activities = if (activity in current) current - activity else current + activity))
        }

        fun selectRange(range: FeedRange) = save(filters.value.copy(range = range))

        private fun save(next: FeedFilters) {
            viewModelScope.launch { filterStore.save(next) }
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
