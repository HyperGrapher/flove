package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.common.getOrNull
import com.hypergrapher.flove.core.database.MemoriesDao
import com.hypergrapher.flove.core.database.toEntity
import com.hypergrapher.flove.core.database.toModel
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.OnThisDayMemory
import com.hypergrapher.flove.core.model.memories.smallPhotoPath
import com.hypergrapher.flove.core.model.music.SongPick
import com.hypergrapher.flove.core.network.MemoriesDataSource
import com.hypergrapher.flove.core.network.StorageDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the feed needs to know: each memory's title, which memories exist, and which I wrote a side of.
 */
data class MemoriesFeedInfo(
    val titles: Map<String, String>,
    val ids: Set<String>,
    val mySideIds: Set<String>,
    /**
     * The phone's list is the whole truth: it was fetched, and it is shorter than the server's cap. Only then does a
     * memory missing from it mean "deleted" (review M11 L9).
     */
    val complete: Boolean = true,
)

/**
 * The couple's memories (docs/design/02-backend.md 4.7). Room holds the list the screens show; a refresh
 * replaces it with `list_memories`. Writes go to the functions and then refresh, so the screens show the
 * server's answer.
 */
@Singleton
class MemoriesRepository
    @Inject
    constructor(
        private val source: MemoriesDataSource,
        private val storage: StorageDataSource,
        private val files: MemoryFileCleanup,
        private val dao: MemoriesDao,
        private val session: SessionRepository,
        @ApplicationScope scope: CoroutineScope,
    ) {
        /** Every memory of the couple, newest first, as Room has it. */
        val memories: Flow<List<Memory>> = dao.observeAll().map { rows -> rows.map { it.toModel() } }

        /** The feed's view of the memories, for titles, Needs you and rows of deleted memories. */
        fun observeFeedInfo(me: String): Flow<MemoriesFeedInfo> =
            combine(dao.observeTitles(), dao.observeSidedIds(me), loadedState) { titles, sided, loaded ->
                MemoriesFeedInfo(
                    titles = titles.associate { it.id to it.title },
                    ids = titles.mapTo(mutableSetOf()) { it.id },
                    mySideIds = sided.toSet(),
                    complete = loaded && titles.size < MEMORY_LIST_CAP,
                )
            }.distinctUntilChanged()

        private val loadedState = MutableStateFlow(false)
        private val onThisDayState = MutableStateFlow<List<OnThisDayMemory>>(emptyList())

        /** Memories from earlier years on today's month and day (Home's card); empty when there are none. */
        val onThisDay: StateFlow<List<OnThisDayMemory>> = onThisDayState.asStateFlow()

        /**
         * True once the list was fetched (or is known from Room). Before that the screens show a placeholder,
         * not "empty".
         */
        val loaded: StateFlow<Boolean> = loadedState.asStateFlow()

        private var lastRefreshNanos = 0L

        // One refresh at a time. A call that arrives while one runs waits for the next run, which covers every call
        // made by then: a burst of events costs two downloads, not one per event (review M11 M4).
        private val refreshLock = Mutex()
        private val refreshRequests = AtomicLong(0)
        private var refreshServed = 0L
        private var lastResult: Outcome<Unit> = Outcome.Success(Unit)

        init {
            scope.launch {
                session.state
                    .map { it is SessionState.SignedIn }
                    .distinctUntilChanged()
                    .collect { signedIn ->
                        if (!signedIn) {
                            onThisDayState.value = emptyList()
                            loadedState.value = false
                        }
                    }
            }
        }

        private fun me(): String? = (session.state.value as? SessionState.SignedIn)?.userId

        /**
         * Fetches the list and "on this day". Deletions by my partner carry no event, so the Memories tab asks again
         * when it opens ([refreshUnlessFresh]).
         */
        suspend fun refresh(): Outcome<Unit> {
            val ticket = refreshRequests.incrementAndGet()
            return refreshLock.withLock {
                if (refreshServed >= ticket) {
                    lastResult
                } else {
                    refreshServed = refreshRequests.get()
                    refreshOnce().also { lastResult = it }
                }
            }
        }

        private suspend fun refreshOnce(): Outcome<Unit> {
            lastRefreshNanos = System.nanoTime()
            val user = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            return when (val list = runCatchingFlove { source.list() }) {
                is Outcome.Failure -> Outcome.Failure(list.error)
                is Outcome.Success -> store(user, list.value)
            }
        }

        private suspend fun store(
            user: String,
            memories: List<Memory>,
        ): Outcome<Unit> {
            // Signed out (or another account) while the list was on its way: the answer belongs to nobody here.
            val written =
                dao.replaceAllIf(
                    stillCurrent = { me() == user },
                    memories = memories.map { it.toEntity() },
                    photos = memories.flatMap { memory -> memory.photos.map { it.toEntity() } },
                    sides = memories.flatMap { memory -> memory.sides.map { it.toEntity() } },
                )
            if (!written) return Outcome.Failure(FloveError.Unauthorized)
            loadedState.value = true
            refreshOnThisDay()
            return Outcome.Success(Unit)
        }

        /** The Memories tab opens right after a change somewhere else: asks again only when the last fetch is old. */
        suspend fun refreshUnlessFresh() {
            val age = System.nanoTime() - lastRefreshNanos
            if (lastRefreshNanos == 0L || age > FRESH_NANOS) refresh()
        }

        /** Home's card: the memories of today's month and day from earlier years. */
        suspend fun refreshOnThisDay() {
            val user = me() ?: return
            val found = runCatchingFlove { source.onThisDay() }.getOrNull() ?: return
            if (me() == user) onThisDayState.value = found
        }

        /** Creates a memory with my side; returns its id. Photos are added afterwards by the upload work. */
        suspend fun create(
            title: String,
            happenedOn: LocalDate?,
            placeName: String?,
            side: String?,
            position: GeoPoint? = null,
            song: SongPick? = null,
        ): Outcome<String> {
            val result = runCatchingFlove { source.create(title, happenedOn, placeName, side, position, song) }
            if (result is Outcome.Success) refresh()
            return result
        }

        /** The creator edits the title, day and place. */
        suspend fun update(
            memoryId: String,
            title: String,
            happenedOn: LocalDate,
            placeName: String?,
            position: GeoPoint? = null,
            song: SongPick? = null,
        ): Outcome<Unit> {
            val result =
                runCatchingFlove { source.update(memoryId, title, happenedOn, placeName, position, song) }
            if (result is Outcome.Success) refresh()
            return result
        }

        /** Writes or replaces my side of the memory. */
        suspend fun setSide(
            memoryId: String,
            body: String,
        ): Outcome<Unit> {
            val result = runCatchingFlove { source.setSide(memoryId, body) }
            if (result is Outcome.Success) refresh()
            return result
        }

        /** Asks my partner to write their side of the memory (a push; at most once per memory per 12 hours). */
        suspend fun askForSide(memoryId: String): Outcome<Unit> = runCatchingFlove { source.askForSide(memoryId) }

        /** Registers a photo the upload has put in the bucket; returns the photo's id. */
        suspend fun addPhoto(
            memoryId: String,
            path: String,
            width: Int,
            height: Int,
        ): Outcome<String> {
            val result = runCatchingFlove { source.addPhoto(memoryId, path, width, height) }
            if (result is Outcome.Success) refresh()
            return result
        }

        /** Removes a photo from the memory and its file from the bucket; the cover moves on the server. */
        suspend fun removePhoto(photoId: String): Outcome<Unit> =
            when (val path = runCatchingFlove { source.removePhoto(photoId) }) {
                is Outcome.Failure -> {
                    Outcome.Failure(path.error)
                }

                is Outcome.Success -> {
                    deleteFiles(listOf(path.value))
                    refresh()
                }
            }

        /** Deletes the memory (the creator only) and its photo files. */
        suspend fun delete(memoryId: String): Outcome<Unit> =
            when (val paths = runCatchingFlove { source.delete(memoryId) }) {
                is Outcome.Failure -> {
                    Outcome.Failure(paths.error)
                }

                is Outcome.Success -> {
                    deleteFiles(paths.value)
                    refresh()
                }
            }

        /** A failed delete is left to the background: the rows are gone, the files follow when the network allows. */
        private suspend fun deleteFiles(paths: List<String>) {
            if (paths.isEmpty()) return
            // Each photo has a small version next to it (review M11 M5); both files go.
            val both = paths.flatMap { listOf(it, smallPhotoPath(it)) }
            if (runCatchingFlove { storage.deleteMemoryPhotos(both) } is Outcome.Failure) files.schedule(both)
        }
    }

/** A memory event arrived (created, a side written, a photo added): the list is fetched again. */
@Singleton
class MemorySyncAction
    @Inject
    constructor(
        private val memories: MemoriesRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) {
            memories.refresh()
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class MemorySyncModule {
    @Binds
    @IntoMap
    @StringKey("memory_created")
    abstract fun created(impl: MemorySyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("memory_side_added")
    abstract fun sideAdded(impl: MemorySyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("memory_photo_added")
    abstract fun photoAdded(impl: MemorySyncAction): SyncAction
}

private const val FRESH_NANOS = 5_000_000_000L

/** `list_memories` answers at most this many memories (newest day first); paging comes with M21. */
const val MEMORY_LIST_CAP = 500
