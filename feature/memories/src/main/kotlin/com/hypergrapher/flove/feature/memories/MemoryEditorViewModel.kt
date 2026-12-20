package com.hypergrapher.flove.feature.memories

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.MemoriesRepository
import com.hypergrapher.flove.core.data.MemoryUploads
import com.hypergrapher.flove.core.data.PremiumRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.model.memories.MEMORY_PLACE_MAX
import com.hypergrapher.flove.core.model.memories.MEMORY_TITLE_MAX
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.MemoryLimits
import com.hypergrapher.flove.core.model.memories.MemoryPhoto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** What the editor shows. A new memory has no [memoryId]; [loaded] is false until an edited memory is found. */
data class MemoryEditorState(
    val memoryId: String? = null,
    val loaded: Boolean = true,
    val title: String = "",
    val date: LocalDate = LocalDate.now(),
    val place: String = "",
    val side: String = "",
    val titleMissing: Boolean = false,
    val saving: Boolean = false,
    /** Photos the memory has on the server. */
    val existing: List<MemoryPhoto> = emptyList(),
    /** Photos picked here that are not uploaded yet; they are uploaded when the memory is saved. */
    val picked: List<Uri> = emptyList(),
    val urls: Map<String, String> = emptyMap(),
    val premium: Boolean = false,
) {
    /** How many photos the memory may still take. */
    val limit: Int get() = MemoryLimits.photos(premium)
    val remaining: Int get() = (limit - existing.size - picked.size).coerceAtLeast(0)
}

/** The memory editor (M11): a memory's title, date, place, my side and photos; photos upload after saving. */
@HiltViewModel
class MemoryEditorViewModel
    @Inject
    constructor(
        private val memories: MemoriesRepository,
        private val uploads: MemoryUploads,
        private val profiles: ProfileRepository,
        premium: PremiumRepository,
        signed: SignedUrls,
    ) : ViewModel() {
        private val photoUrls = MemoryPhotoUrls(signed)
        private val form = MutableStateFlow(MemoryEditorState())
        private var opened = false

        /** Which side of the memory I wrote before editing, so an unchanged side is not sent again. */
        private var sideBefore = ""

        val state: StateFlow<MemoryEditorState> =
            combine(form, memories.memories, premium.state, photoUrls.urls) { form, list, prem, urls ->
                val existing = form.memoryId?.let { id -> list.firstOrNull { it.id == id }?.photos }.orEmpty()
                form.copy(existing = existing, premium = prem.isPremium, urls = urls)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MemoryEditorState())

        init {
            viewModelScope.launch {
                state
                    .map { it.existing.map { photo -> photo.path } }
                    .distinctUntilChanged()
                    .collect { photoUrls.ensure(it) }
            }
        }

        /**
         * Opens the editor once: a new memory (with [prefillTitle] when a question asked for it) or the memory [memoryId]
         * whose fields are filled in from the list.
         */
        fun open(
            memoryId: String?,
            prefillTitle: String?,
        ) {
            if (opened) return
            opened = true
            if (memoryId == null) {
                form.update { it.copy(title = prefillTitle.orEmpty().take(MEMORY_TITLE_MAX)) }
                return
            }
            form.update { it.copy(memoryId = memoryId, loaded = false) }
            viewModelScope.launch {
                val memory =
                    memories.memories
                        .map { list ->
                            list.firstOrNull { it.id == memoryId }
                        }.filterNotNull()
                        .first()
                val me = profiles.observeMe().first()?.id
                sideBefore = me?.let { memory.sideOf(it)?.body }.orEmpty()
                form.update {
                    it.copy(
                        loaded = true,
                        title = memory.title,
                        date = memory.happenedOn,
                        place = memory.placeName.orEmpty(),
                        side = sideBefore,
                    )
                }
            }
        }

        fun setTitle(title: String) {
            form.update { it.copy(title = title.take(MEMORY_TITLE_MAX), titleMissing = false) }
        }

        fun setDate(day: LocalDate) {
            form.update { it.copy(date = day) }
        }

        fun setPlace(place: String) {
            form.update { it.copy(place = place.take(MEMORY_PLACE_MAX)) }
        }

        fun setSide(side: String) {
            form.update { it.copy(side = side.take(SIDE_MAX)) }
        }

        /** Keeps the photos picked, up to what the memory may still take. */
        fun addPicked(uris: List<Uri>) {
            form.update { it.copy(picked = it.picked + uris.take(state.value.remaining)) }
        }

        fun removePicked(uri: Uri) {
            form.update { it.copy(picked = it.picked - uri) }
        }

        /** Takes a photo off an edited memory at once; the photo is gone from the server when this succeeds. */
        suspend fun removeExisting(photoId: String): Outcome<Unit> = memories.removePhoto(photoId)

        /**
         * Saves the memory: creates it or updates it (with my side when it changed), then queues the picked photos for
         * upload. The title is required; the server checks the rest.
         */
        suspend fun save(): Outcome<Unit> {
            val f = form.value
            val title = f.title.trim()
            if (title.isEmpty()) {
                form.update { it.copy(titleMissing = true) }
                return Outcome.Failure(FloveError.Validation(field = "title"))
            }
            val place = f.place.trim().ifEmpty { null }
            val side = f.side.trim()
            form.update { it.copy(saving = true) }
            try {
                val id: String =
                    when (val memoryId = f.memoryId) {
                        null -> {
                            when (val created = memories.create(title, f.date, place, side.ifEmpty { null })) {
                                is Outcome.Success -> created.value
                                is Outcome.Failure -> return created
                            }
                        }

                        else -> {
                            when (val updated = memories.update(memoryId, title, f.date, place)) {
                                is Outcome.Failure -> return updated
                                is Outcome.Success -> Unit
                            }
                            if (side.isNotEmpty() && side != sideBefore) {
                                when (val written = memories.setSide(memoryId, side)) {
                                    is Outcome.Failure -> return written
                                    is Outcome.Success -> Unit
                                }
                            }
                            memoryId
                        }
                    }
                if (f.picked.isNotEmpty()) uploads.stageAndEnqueue(id, f.picked)
                return Outcome.Success(Unit)
            } finally {
                form.update { it.copy(saving = false) }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
