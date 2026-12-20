package com.hypergrapher.flove.feature.memories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.MemoriesRepository
import com.hypergrapher.flove.core.data.MemoryUploadProgress
import com.hypergrapher.flove.core.data.MemoryUploads
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.RitualsRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.rituals.NudgeResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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
        private val rituals: RitualsRepository,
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

        val state: StateFlow<MemoryDetailState> =
            combine(target, people, photoUrls.urls, progress) { (memory, loaded), who, urls, uploading ->
                MemoryDetailState(
                    memory = memory,
                    gone = loaded && memory == null && openId.value != null,
                    myId = who.myId,
                    myName = who.myName,
                    partnerId = who.partnerId,
                    partnerName = who.partnerName,
                    urls = urls,
                    uploading = uploading,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MemoryDetailState())

        init {
            viewModelScope.launch {
                target
                    .map { (memory, _) -> memory?.photos?.map { it.path }.orEmpty() }
                    .distinctUntilChanged()
                    .collect { photoUrls.ensure(it) }
            }
        }

        /** Shows the memory with [id]; called when its screen opens. */
        fun open(id: String) {
            openId.value = id
        }

        /** The screen came to the foreground: the memories are fetched again, unless they were a moment ago. */
        fun onStart() {
            viewModelScope.launch { memories.refreshUnlessFresh() }
        }

        suspend fun saveSide(
            memoryId: String,
            body: String,
        ): Outcome<Unit> = memories.setSide(memoryId, body)

        /** A reminder to the partner to write their side; the server limits how many one day. */
        suspend fun askPartner(): Outcome<NudgeResult> = rituals.sendNudge()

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
