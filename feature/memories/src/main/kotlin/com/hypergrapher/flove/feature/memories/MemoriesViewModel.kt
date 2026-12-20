package com.hypergrapher.flove.feature.memories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.data.MemoriesRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.OnThisDayMemory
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

/** The two ways the Memories tab shows the memories: a timeline of cards, or a grid of photos. */
enum class MemoriesView { Timeline, Grid }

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
)

@HiltViewModel
class MemoriesViewModel
    @Inject
    constructor(
        private val memories: MemoriesRepository,
        profiles: ProfileRepository,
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

        val state: StateFlow<MemoriesUiState> =
            combine(loaded, memories.onThisDay, people, photoUrls.urls, view) { list, onThisDay, who, urls, shown ->
                MemoriesUiState(
                    memories = list,
                    onThisDay = onThisDay.firstOrNull(),
                    myId = who.myId,
                    myName = who.myName,
                    partnerId = who.partnerId,
                    partnerName = who.partnerName,
                    urls = urls,
                    view = shown,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MemoriesUiState())

        init {
            // The timeline needs the covers; the grid needs every photo. Each is signed once.
            viewModelScope.launch {
                combine(memories.memories, view) { list, shown -> photoPaths(list, shown) }
                    .distinctUntilChanged()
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
                    MemoriesView.Timeline -> list.mapNotNull { it.cover?.path }
                    MemoriesView.Grid -> list.flatMap { memory -> memory.photos.map { it.path } }
                }
        }
    }
