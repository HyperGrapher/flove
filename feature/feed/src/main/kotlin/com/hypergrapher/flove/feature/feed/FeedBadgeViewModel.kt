package com.hypergrapher.flove.feature.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.data.FeedRepository
import com.hypergrapher.flove.core.model.feed.FeedBuilder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * The Feed tab's badge: the Needs-you count, read from the same shared snapshot as the feed's Needs-you chip so the
 * two always agree (docs/design/05-feed.md §3, review M08 M8).
 */
@HiltViewModel
class FeedBadgeViewModel
    @Inject
    constructor(
        feed: FeedRepository,
    ) : ViewModel() {
        val needsYouCount: StateFlow<Int> =
            feed.feed
                .map { snapshot -> snapshot?.let { FeedBuilder.needsYouCount(it.items) } ?: 0 }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
