package com.hypergrapher.flove.feature.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.FeedRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.model.feed.FeedBuilder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * The Feed tab's badge: the Needs-you count, computed with the same rule as the feed's Needs-you chip so the two
 * always agree (docs/design/05-feed.md §3).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FeedBadgeViewModel
    @Inject
    constructor(
        feed: FeedRepository,
        profiles: ProfileRepository,
        couples: CoupleRepository,
    ) : ViewModel() {
        val needsYouCount: StateFlow<Int> =
            combine(profiles.observeMe(), couples.observe()) { me, couple ->
                val meId = me?.id
                val coupleId = couple?.couple?.id
                if (meId == null || coupleId == null) null else meId to coupleId
            }.flatMapLatest { ids ->
                if (ids == null) {
                    flowOf(0)
                } else {
                    feed.observeItems(ids.first, ids.second).map { FeedBuilder.needsYouCount(it) }
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
