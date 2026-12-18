package com.hypergrapher.flove.feature.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.FeedFiltersRepository
import com.hypergrapher.flove.core.data.FeedRepository
import com.hypergrapher.flove.core.data.FeedSnapshot
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.feed.FeedBuilder
import com.hypergrapher.flove.core.model.feed.FeedChip
import com.hypergrapher.flove.core.model.feed.FeedDaySection
import com.hypergrapher.flove.core.model.feed.FeedFilters
import com.hypergrapher.flove.core.model.feed.FeedRange
import com.hypergrapher.flove.core.model.feed.FeedRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

data class FeedUiState(
    val loaded: Boolean = false,
    val sections: List<FeedDaySection> = emptyList(),
    val filters: FeedFilters = FeedFilters(),
    val needsYouCount: Int = 0,
    val unreadCount: Int = 0,
    /**
     * True when the default filters (everything of my partner) would show at least one row; tells "nothing yet" from
     * "my filters hide everything" (review M08 M7).
     */
    val hasEvents: Boolean = false,
    val me: String = "",
    val partnerName: String = "",
    val today: LocalDate = LocalDate.now(),
    /** What the relative times are measured against. */
    val now: Instant = Instant.now(),
    /** "Mark all read" was just pressed and can still be undone (review M08 L7). */
    val undoVisible: Boolean = false,
)

@HiltViewModel
class FeedViewModel
    @Inject
    constructor(
        private val feed: FeedRepository,
        profiles: ProfileRepository,
        private val clock: Clock,
        private val filterStore: FeedFiltersRepository,
    ) : ViewModel() {
        /** The stored filters; the list updates as soon as a change is saved. */
        private val filters: StateFlow<FeedFilters> =
            filterStore.filters.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), FeedFilters())

        private val undoIds = MutableStateFlow<List<String>>(emptyList())
        private var commitJob: Job? = null

        val state: StateFlow<FeedUiState> =
            combine(feed.feed, profiles.observePartner(), filters, undoIds) { snapshot, partner, f, undo ->
                if (snapshot == null) {
                    FeedUiState()
                } else {
                    build(snapshot, partner?.displayName.orEmpty(), f, undo.isNotEmpty())
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), FeedUiState())

        init {
            viewModelScope.launch {
                // Pulls the newest events once per open; the cache answers in the meantime.
                val snapshot = feed.feed.filterNotNull().first()
                feed.refreshLatest(snapshot.coupleId)
                feed.fetchMissingQuestionItems(snapshot.coupleId, snapshot.today)
            }
        }

        private fun build(
            snapshot: FeedSnapshot,
            partnerName: String,
            f: FeedFilters,
            undoVisible: Boolean,
        ): FeedUiState {
            val items = snapshot.items
            val visible = FeedBuilder.filter(items, f, snapshot.me, snapshot.today)
            return FeedUiState(
                loaded = true,
                sections = FeedBuilder.days(FeedBuilder.rows(visible)),
                filters = f,
                needsYouCount = FeedBuilder.needsYouCount(items),
                unreadCount = FeedBuilder.unreadCount(items),
                hasEvents = FeedBuilder.filter(items, FeedFilters(), snapshot.me, snapshot.today).isNotEmpty(),
                me = snapshot.me,
                partnerName = partnerName,
                today = snapshot.today,
                now = clock.now(),
                undoVisible = undoVisible,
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

        /**
         * Marks everything read here at once and keeps the server call back for [UNDO_WINDOW_MS], so "Undo" only has
         * to remove local marks (review M08 L7).
         */
        fun markAllRead() {
            viewModelScope.launch {
                val coupleId = feed.feed.value?.coupleId ?: return@launch
                commitJob?.cancel()
                val ids = feed.markAllReadLocally(coupleId)
                if (ids.isEmpty()) return@launch
                undoIds.value = ids
                commitJob =
                    launch {
                        delay(UNDO_WINDOW_MS)
                        undoIds.value = emptyList()
                        feed.commitMarkAll()
                    }
            }
        }

        fun undoMarkAllRead() {
            val ids = undoIds.value
            if (ids.isEmpty()) return
            commitJob?.cancel()
            undoIds.value = emptyList()
            viewModelScope.launch { feed.undoMarkRead(ids) }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val UNDO_WINDOW_MS = 6_000L
        }
    }
