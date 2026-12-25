package com.hypergrapher.flove.feature.memories

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.common.flatMap
import com.hypergrapher.flove.core.common.map
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.MemoriesRepository
import com.hypergrapher.flove.core.data.MemoryUploads
import com.hypergrapher.flove.core.data.PremiumRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.data.SongsRepository
import com.hypergrapher.flove.core.data.coupleToday
import com.hypergrapher.flove.core.location.DeviceLocation
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.memories.MEMORY_PLACE_MAX
import com.hypergrapher.flove.core.model.memories.MEMORY_TITLE_MAX
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.MemoryLimits
import com.hypergrapher.flove.core.model.memories.MemoryPhoto
import com.hypergrapher.flove.core.model.music.ChosenSong
import com.hypergrapher.flove.core.model.music.SongChoice
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** What the editor shows. A new memory has no [memoryId]; [loaded] is false until an edited memory is found. */
data class MemoryEditorState(
    val memoryId: String? = null,
    val loaded: Boolean = true,
    val title: String = "",
    /** The day shown. A new memory starts on the couple's today; see [dateChanged]. */
    val date: LocalDate = LocalDate.now(),
    /** The couple's today: the latest day the date picker allows (the server refuses later days). */
    val today: LocalDate = LocalDate.now(),
    /** The person picked a day. A new memory whose day was not changed asks the server for its own today. */
    val dateChanged: Boolean = false,
    val place: String = "",
    val side: String = "",
    /** Where it happened, picked on the map (M20). */
    val position: GeoPoint? = null,
    /** Its song (M21C). */
    val song: SongChoice = SongChoice(),
    val titleMissing: Boolean = false,
    val saving: Boolean = false,
    /** Photos the memory has on the server. */
    val existing: List<MemoryPhoto> = emptyList(),
    /** Photos picked here that are not uploaded yet; they are uploaded when the memory is saved. */
    val picked: List<Uri> = emptyList(),
    val urls: Map<String, String> = emptyMap(),
    val premium: Boolean = false,
    /** Photos of an earlier save that are still on this phone, on their way to the server (review M11 L3). */
    val pending: Int = 0,
) {
    /** How many photos the memory may still take. */
    val limit: Int get() = MemoryLimits.photos(premium)
    val remaining: Int get() = (limit - existing.size - pending - picked.size).coerceAtLeast(0)
}

/** The memory editor (M11): a memory's title, date, place, my side and photos; photos upload after saving. */
@HiltViewModel
class MemoryEditorViewModel
    @Inject
    constructor(
        private val handle: SavedStateHandle,
        private val memories: MemoriesRepository,
        private val uploads: MemoryUploads,
        private val profiles: ProfileRepository,
        couples: CoupleRepository,
        private val clock: Clock,
        private val device: DeviceLocation,
        private val songs: SongsRepository,
        premium: PremiumRepository,
        signed: SignedUrls,
    ) : ViewModel() {
        private val photoUrls = MemoryPhotoUrls(signed)

        // True when the form was rebuilt from the saved state (the app process was stopped): what was typed stays.
        private val restored: Boolean = handle.contains(KEY_DIRTY)
        private val form = MutableStateFlow(restoredForm())
        private var opened = false

        private fun restoredForm(): MemoryEditorState {
            if (!restored) return MemoryEditorState()
            val picked =
                handle
                    .get<ArrayList<String>>(KEY_PICKED)
                    .orEmpty()
                    .map(Uri::parse)
                    // a copy that was cleared from the cache is gone: the photo cannot be uploaded any more
                    .filter { it.scheme != "file" || File(it.path.orEmpty()).exists() }
            val day: Long? = handle[KEY_DATE]
            return MemoryEditorState(
                title = handle[KEY_TITLE] ?: "",
                place = handle[KEY_PLACE] ?: "",
                side = handle[KEY_SIDE] ?: "",
                position = handle.get<DoubleArray>(KEY_POSITION)?.let { GeoPoint(it[0], it[1]) },
                date = day?.let(LocalDate::ofEpochDay) ?: LocalDate.now(),
                dateChanged = handle[KEY_DATE_CHANGED] ?: false,
                picked = picked,
                song = SongChoice.restore(handle[KEY_SONG]) ?: SongChoice(),
            )
        }

        /** Keeps what was typed and picked in the saved state, so the form survives the app being stopped (C1). */
        private fun keep() {
            val f = form.value
            handle[KEY_DIRTY] = true
            handle[KEY_TITLE] = f.title
            handle[KEY_PLACE] = f.place
            handle[KEY_SIDE] = f.side
            handle[KEY_POSITION] = f.position?.let { doubleArrayOf(it.lat, it.lng) }
            handle[KEY_DATE] = f.date.toEpochDay()
            handle[KEY_DATE_CHANGED] = f.dateChanged
            handle[KEY_SONG] = f.song.keep()
            handle[KEY_PICKED] = ArrayList(f.picked.map(Uri::toString))
        }

        private fun forget() {
            listOf(
                KEY_DIRTY,
                KEY_TITLE,
                KEY_PLACE,
                KEY_SIDE,
                KEY_POSITION,
                KEY_DATE,
                KEY_DATE_CHANGED,
                KEY_PICKED,
                KEY_SONG,
            ).forEach { handle.remove<Any>(it) }
        }

        /** The couple's day (the server's rule, not the phone's calendar): null until the couple is known. */
        private val coupleDay: Flow<LocalDate?> =
            couples
                .coupleToday(clock)
                .map<LocalDate, LocalDate?> { it }
                .onStart { emit(null) }

        /** Photos of this memory that wait on the phone; refreshed whenever its upload changes. */
        private val pending: Flow<Int> =
            form
                .map { it.memoryId }
                .distinctUntilChanged()
                .flatMapLatest { id ->
                    if (id == null) {
                        flowOf(0)
                    } else {
                        uploads.progress(id).map { uploads.stagedCount(id) }.onStart { emit(uploads.stagedCount(id)) }
                    }
                }

        private val saved = MutableSharedFlow<Outcome<Unit>>(extraBufferCapacity = 1)

        /** How a save ended; the screen closes on success and tells the person on failure. */
        val saveResults: SharedFlow<Outcome<Unit>> = saved.asSharedFlow()

        /** Which side of the memory I wrote before editing, so an unchanged side is not sent again. */
        private var sideBefore = ""

        val state: StateFlow<MemoryEditorState> =
            combine(
                form,
                memories.memories,
                premium.state,
                photoUrls.urls,
                combine(coupleDay, pending, ::Pair),
            ) { form, list, prem, urls, (day, waiting) ->
                val existing = form.memoryId?.let { id -> list.firstOrNull { it.id == id }?.photos }.orEmpty()
                val today = day ?: clock.now().atZone(ZoneId.systemDefault()).toLocalDate()
                // A new memory whose day was never chosen follows the couple's today (it may roll over at 03:00).
                val shown = if (form.dateChanged || form.memoryId != null) form.date else today
                form.copy(
                    existing = existing,
                    premium = prem.isPremium,
                    urls = urls,
                    date = shown,
                    today = today,
                    pending = waiting,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MemoryEditorState())

        init {
            viewModelScope.launch {
                state
                    .map { it.existing.map { photo -> photo.smallPath } }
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
                if (!restored) form.update { it.copy(title = prefillTitle.orEmpty().take(MEMORY_TITLE_MAX)) }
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
                    // what was typed before the app was stopped wins over what the memory says
                    if (restored) {
                        it.copy(loaded = true)
                    } else {
                        it.copy(
                            loaded = true,
                            title = memory.title,
                            date = memory.happenedOn,
                            place = memory.placeName.orEmpty(),
                            side = sideBefore,
                            position = memory.position,
                            song = SongChoice(was = memory.songId),
                        )
                    }
                }
            }
        }

        fun setTitle(title: String) {
            form.update { it.copy(title = title.take(MEMORY_TITLE_MAX), titleMissing = false) }
            keep()
        }

        fun setDate(day: LocalDate) {
            form.update { it.copy(date = day, dateChanged = true) }
            keep()
        }

        fun setPlace(place: String) {
            form.update { it.copy(place = place.take(MEMORY_PLACE_MAX)) }
            keep()
        }

        /** Puts the memory on the map, or takes it off. An empty place gets the spot's name when the phone knows it. */
        fun setPosition(position: GeoPoint?) {
            form.update { it.copy(position = position) }
            keep()
            if (position == null || form.value.place.isNotBlank()) return
            viewModelScope.launch {
                val name = device.nameOf(position) ?: return@launch
                if (form.value.place.isBlank() && form.value.position == position) setPlace(name)
            }
        }

        /** Where the picker starts: this memory's spot, or the newest one that has a spot. */
        suspend fun pickerStart(): GeoPoint? =
            form.value.position ?: memories.memories.first().firstNotNullOfOrNull { it.position }

        /** "Where I am now"; null when the phone cannot tell. */
        suspend fun here(): GeoPoint? = device.current()?.point

        /** Puts a song on the memory; null takes it off. */
        fun setSong(song: ChosenSong?) {
            form.update { it.copy(song = if (song == null) it.song.remove() else it.song.choose(song)) }
            keep()
        }

        fun setSide(side: String) {
            form.update { it.copy(side = side.take(SIDE_MAX)) }
            keep()
        }

        /**
         * Keeps the photos picked, up to what the memory may still take. Returns how many did not fit, so the screen
         * can say so instead of dropping them silently (review M11 L3).
         */
        fun addPicked(uris: List<Uri>): Int {
            val room = state.value.remaining
            // The picker's access ends with the app process: each photo is copied to app storage first (C1).
            val taking = uris.take(room)
            viewModelScope.launch {
                val copies = taking.mapNotNull { uploads.keepCopy(it) }
                form.update { it.copy(picked = it.picked + copies) }
                keep()
            }
            return (uris.size - room).coerceAtLeast(0)
        }

        fun removePicked(uri: Uri) {
            form.update { it.copy(picked = it.picked - uri) }
            keep()
            viewModelScope.launch { uploads.forgetCopies(listOf(uri)) }
        }

        /** Takes a photo off an edited memory at once; the photo is gone from the server when this succeeds. */
        suspend fun removeExisting(photoId: String): Outcome<Unit> = memories.removePhoto(photoId)

        /**
         * Saves the memory: creates it or updates it (with my side when it changed), then queues the picked photos for
         * upload. The title is required; the server checks the rest. It runs in the view model's scope, so leaving the
         * screen cannot cancel it between the memory and its photos (review M11 L8); the result is on [saveResults].
         */
        fun save() {
            if (form.value.saving) return
            viewModelScope.launch { saved.emit(saveNow()) }
        }

        private suspend fun saveNow(): Outcome<Unit> {
            val f = form.value
            val title = f.title.trim()
            if (title.isEmpty()) {
                form.update { it.copy(titleMissing = true) }
                return Outcome.Failure(FloveError.Validation(field = "title"))
            }
            form.update { it.copy(saving = true) }
            try {
                val written = writeMemory(f, title)
                if (written is Outcome.Success && f.picked.isNotEmpty()) {
                    uploads.stageAndEnqueue(written.value, f.picked)
                    uploads.forgetCopies(f.picked)
                }
                if (written is Outcome.Success) {
                    forget()
                    // the song came with the memory: Our songs learns about it now
                    if (f.song.pick != null) songs.refresh()
                }
                return written.map { Unit }
            } finally {
                form.update { it.copy(saving = false) }
            }
        }

        /** Creates the memory, or updates it and writes my side when it changed. Returns the memory's id. */
        private suspend fun writeMemory(
            f: MemoryEditorState,
            title: String,
        ): Outcome<String> {
            val place = f.place.trim().ifEmpty { null }
            val side = f.side.trim()
            // A day nobody chose is left to the server: its couple day is the one rule that decides what "today" is.
            val memoryId =
                f.memoryId ?: return memories.create(
                    title,
                    f.date.takeIf { f.dateChanged },
                    place,
                    side.ifEmpty { null },
                    f.position,
                    f.song.pick,
                )
            return memories.update(memoryId, title, f.date, place, f.position, f.song.pick).flatMap {
                if (side.isEmpty() || side == sideBefore) {
                    Outcome.Success(memoryId)
                } else {
                    memories.setSide(memoryId, side).map { memoryId }
                }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val KEY_DIRTY = "dirty"
            const val KEY_TITLE = "title"
            const val KEY_PLACE = "place"
            const val KEY_SIDE = "side"
            const val KEY_POSITION = "position"
            const val KEY_DATE = "date"
            const val KEY_DATE_CHANGED = "dateChanged"
            const val KEY_PICKED = "picked"
            const val KEY_SONG = "song"
        }
    }
