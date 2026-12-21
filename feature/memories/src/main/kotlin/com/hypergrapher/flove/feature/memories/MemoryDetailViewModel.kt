package com.hypergrapher.flove.feature.memories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.MemoriesRepository
import com.hypergrapher.flove.core.data.MemoryUploadProgress
import com.hypergrapher.flove.core.data.MemoryUploads
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.model.memories.Memory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One memory as its detail shows it. [gone] is true once the list is fetched and the memory is not in it. */
data class MemoryDetailState(
    val memory: Memory? = null,
    val gone: Boolean = false,
    val myId: String? = null,
    val myName: String = "",
    val partnerId: String? = null,
    val partnerName: String = "",
    /** Signed URLs of this memory's photos, by storage path. */
    val urls: Map<String, String> = emptyMap(),
    /** Photos still on their way to the server, while the memory is being uploaded. */
    val uploading: MemoryUploadProgress? = null,
    /** Photos wait on this phone and no upload is queued: "Try again" is offered (review M11 M1). */
    val uploadStalled: Boolean = false,
    /** Photos the server refused because of the photo limit, until the person has seen the note (L3). */
    val overLimit: Int = 0,
) {
    /** Only the one who created the memory can edit or delete it. */
    val isCreator: Boolean get() = memory != null && memory.createdBy == myId
}

/** The memory on screen: its sides, photos and the actions on them. [open] picks the memory of the entry. */
@HiltViewModel
class MemoryDetailViewModel
    @Inject
    constructor(
        private val memories: MemoriesRepository,
        profiles: ProfileRepository,
        private val uploads: MemoryUploads,
        signed: SignedUrls,
    ) : ViewModel() {
        private val photoUrls = MemoryPhotoUrls(signed)
        private val openId = MutableStateFlow<String?>(null)

        private val target: Flow<Pair<Memory?, Boolean>> =
            combine(openId, memories.memories, memories.loaded) { id, list, loaded ->
                list.firstOrNull { it.id == id } to loaded
            }

        private val people =
            combine(profiles.observeMe(), profiles.observePartner()) { me, partner ->
                People(me?.id, me?.displayName.orEmpty(), partner?.id, partner?.displayName.orEmpty())
            }

        private val progress: Flow<MemoryUploadProgress?> =
            openId.flatMapLatest { id -> if (id == null) flowOf(null) else uploads.progress(id) }

        private val stalled: Flow<Boolean> =
            openId.flatMapLatest { id -> if (id == null) flowOf(false) else uploads.stalled(id) }

        private val overLimit: Flow<Int> =
            openId.flatMapLatest { id -> if (id == null) flowOf(0) else uploads.limitNotice(id) }

        /** The id for which one fresh fetch still did not find the memory: only then it is "gone" (review M11 M3). */
        private val missingAfterFetch = MutableStateFlow<String?>(null)
        private var seenId: String? = null

        private data class Upload(
            val progress: MemoryUploadProgress?,
            val stalled: Boolean,
            val overLimit: Int,
        )

        private val upload = combine(progress, stalled, overLimit, ::Upload)

        val state: StateFlow<MemoryDetailState> =
            combine(
                target,
                people,
                photoUrls.urls,
                upload,
                missingAfterFetch,
            ) { (memory, loaded), who, urls, up, missing ->
                if (memory != null) seenId = memory.id
                val id = openId.value
                MemoryDetailState(
                    memory = memory,
                    // Gone: it was on screen and the list no longer has it, or a fresh fetch did not find it.
                    gone = memory == null && id != null && loaded && (seenId == id || missing == id),
                    myId = who.myId,
                    myName = who.myName,
                    partnerId = who.partnerId,
                    partnerName = who.partnerName,
                    urls = urls,
                    uploading = up.progress,
                    uploadStalled = up.stalled,
                    overLimit = up.overLimit,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MemoryDetailState())

        init {
            viewModelScope.launch {
                target
                    .map { (memory, _) -> memory?.let { photoPathsToSign(it) }.orEmpty() }
                    .distinctUntilChanged()
                    .collect { photoUrls.ensure(it) }
            }
        }

        /** Signs the full photos for the viewer. */
        suspend fun ensureFull(paths: List<String>) = photoUrls.ensure(paths)

        /** The cover is shown at full size, the thumbnails use the small version (review M11 M5). */
        private fun photoPathsToSign(memory: Memory): List<String> =
            listOfNotNull(memory.cover?.path) + memory.photos.map { it.smallPath }

        /**
         * Shows the memory with [id]; called when its screen opens. A memory that is not in the cache yet (opened from
         * its push before the sync arrived) is fetched once before the screen decides it is gone.
         */
        fun open(id: String) {
            openId.value = id
            if (seenId != id) seenId = null
            viewModelScope.launch {
                if (memories.memories.first().none { it.id == id }) {
                    memories.refresh()
                    if (memories.memories.first().none { it.id == id }) missingAfterFetch.value = id
                }
            }
        }

        /** The screen came to the foreground: the memories are fetched again, unless they were a moment ago. */
        fun onStart() {
            viewModelScope.launch { memories.refreshUnlessFresh() }
        }

        suspend fun saveSide(
            memoryId: String,
            body: String,
        ): Outcome<Unit> = memories.setSide(memoryId, body)

        /** Asks the partner for their side of this memory (its own push; once per memory per 12 hours, M2). */
        suspend fun askPartner(memoryId: String): Outcome<Unit> = memories.askForSide(memoryId)

        /** "Try again" for photos that did not go up (review M11 M1). */
        fun retryUpload(memoryId: String) {
            viewModelScope.launch { uploads.retry(memoryId) }
        }

        fun dismissOverLimit(memoryId: String) = uploads.dismissLimitNotice(memoryId)

        suspend fun delete(memoryId: String): Outcome<Unit> = memories.delete(memoryId)

        private data class People(
            val myId: String?,
            val myName: String,
            val partnerId: String?,
            val partnerName: String,
        )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
