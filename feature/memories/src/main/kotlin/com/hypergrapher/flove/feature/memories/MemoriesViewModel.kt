package com.hypergrapher.flove.feature.memories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.data.MemoriesRepository
import com.hypergrapher.flove.core.data.PremiumRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.model.memories.FREE_PHOTO_LIMIT
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.MemoryLimits
import com.hypergrapher.flove.core.model.memories.OnThisDayMemory
import com.hypergrapher.flove.core.model.memories.smallPhotoPath
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** How the Memories tab shows the memories: a timeline of cards, a grid of photos, or on the map (M20). */
enum class MemoriesView { Timeline, Grid, Places }

/** What the Memories tab shows. [memories] is null until the first fetch: the tab shows placeholders, not "empty". */
data class MemoriesUiState(
    val memories: List<Memory>? = null,
    val onThisDay: OnThisDayMemory? = null,
    val myId: String? = null,
    val myName: String = "",
    val partnerId: String? = null,
    val partnerName: String = "",
    /** Signed URLs of the photos on screen, by storage path. */
    val urls: Map<String, String> = emptyMap(),
    val view: MemoriesView = MemoriesView.Timeline,
    /** How many photos a memory may hold (10, or 30 with Premium): the empty state names it. */
    val photoLimit: Int = FREE_PHOTO_LIMIT,
    /** The map of our memories needs it. */
    val premium: Boolean = false,
)

@HiltViewModel
class MemoriesViewModel
    @Inject
    constructor(
        private val memories: MemoriesRepository,
        profiles: ProfileRepository,
        premium: PremiumRepository,
        signed: SignedUrls,
    ) : ViewModel() {
        private val photoUrls = MemoryPhotoUrls(signed)
        private val view = MutableStateFlow(MemoriesView.Timeline)

        private val loaded: Flow<List<Memory>?> =
            combine(memories.memories, memories.loaded) { list, ready -> if (ready) list else null }

        private val people =
            combine(profiles.observeMe(), profiles.observePartner()) { me, partner ->
                People(me?.id, me?.displayName.orEmpty(), partner?.id, partner?.displayName.orEmpty())
            }

        private data class Shown(
            val list: List<Memory>?,
            val onThisDay: List<OnThisDayMemory>,
            val urls: Map<String, String>,
            val view: MemoriesView,
        )

        private val shown = combine(loaded, memories.onThisDay, photoUrls.urls, view, ::Shown)

        val state: StateFlow<MemoriesUiState> =
            combine(shown, people, premium.state) { now, who, prem ->
                MemoriesUiState(
                    memories = now.list,
                    onThisDay = now.onThisDay.firstOrNull(),
                    myId = who.myId,
                    myName = who.myName,
                    partnerId = who.partnerId,
                    partnerName = who.partnerName,
                    urls = now.urls,
                    view = now.view,
                    photoLimit = MemoryLimits.photos(prem.isPremium),
                    premium = prem.isPremium,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MemoriesUiState())

        init {
            // The timeline needs the covers; the grid needs every photo. Each is signed once.
            viewModelScope.launch {
                combine(memories.memories, view, memories.onThisDay) { list, shown, onThisDay ->
                    photoPaths(list, shown) + onThisDay.mapNotNull { it.coverPath?.let(::smallPhotoPath) }
                }.distinctUntilChanged()
                    .collect { photoUrls.ensure(it) }
            }
        }

        /** The Memories tab came to the foreground: the list is fetched again, unless it was fetched a moment ago. */
        fun onStart() {
            viewModelScope.launch { memories.refreshUnlessFresh() }
        }

        fun selectView(shown: MemoriesView) {
            view.value = shown
        }

        private data class People(
            val myId: String?,
            val myName: String,
            val partnerId: String?,
            val partnerName: String,
        )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L

            fun photoPaths(
                list: List<Memory>,
                shown: MemoriesView,
            ): List<String> =
                when (shown) {
                    MemoriesView.Timeline, MemoriesView.Places -> list.mapNotNull { it.cover?.smallPath }
                    MemoriesView.Grid -> list.flatMap { memory -> memory.photos.map { it.smallPath } }
                }
        }
    }
