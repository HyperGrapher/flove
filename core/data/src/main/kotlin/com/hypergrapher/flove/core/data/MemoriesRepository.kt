package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.common.getOrNull
import com.hypergrapher.flove.core.database.MemoriesDao
import com.hypergrapher.flove.core.database.toEntity
import com.hypergrapher.flove.core.database.toModel
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.OnThisDayMemory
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
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the feed needs to know: each memory's title, which memories exist, and which I wrote a side of.
 */
data class MemoriesFeedInfo(
    val titles: Map<String, String>,
    val ids: Set<String>,
    val mySideIds: Set<String>,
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
            combine(dao.observeTitles(), dao.observeSidedIds(me)) { titles, sided ->
                MemoriesFeedInfo(
                    titles = titles.associate { it.id to it.title },
                    ids = titles.mapTo(mutableSetOf()) { it.id },
                    mySideIds = sided.toSet(),
                )
            }.distinctUntilChanged()

        private val onThisDayState = MutableStateFlow<List<OnThisDayMemory>>(emptyList())

        /** Memories from earlier years on today's month and day (Home's card); empty when there are none. */
        val onThisDay: StateFlow<List<OnThisDayMemory>> = onThisDayState.asStateFlow()

        private val loadedState = MutableStateFlow(false)

        /**
         * True once the list was fetched (or is known from Room). Before that the screens show a placeholder,
         * not "empty".
         */
        val loaded: StateFlow<Boolean> = loadedState.asStateFlow()

        private var lastRefreshNanos = 0L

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
            lastRefreshNanos = System.nanoTime()
            if (me() == null) return Outcome.Failure(FloveError.Unauthorized)
            val memories =
                when (val list = runCatchingFlove { source.list() }) {
                    is Outcome.Failure -> return Outcome.Failure(list.error)
                    is Outcome.Success -> list.value
                }
            dao.replaceAll(
                memories = memories.map { it.toEntity() },
                photos = memories.flatMap { memory -> memory.photos.map { it.toEntity() } },
                sides = memories.flatMap { memory -> memory.sides.map { it.toEntity() } },
            )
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
            if (me() == null) return
            runCatchingFlove { source.onThisDay() }.getOrNull()?.let { onThisDayState.value = it }
        }

        /** Creates a memory with my side; returns its id. Photos are added afterwards by the upload work. */
        suspend fun create(
            title: String,
            happenedOn: LocalDate?,
            placeName: String?,
            side: String?,
        ): Outcome<String> {
            val result = runCatchingFlove { source.create(title, happenedOn, placeName, side) }
            if (result is Outcome.Success) refresh()
            return result
        }

        /** The creator edits the title, day and place. */
        suspend fun update(
            memoryId: String,
            title: String,
            happenedOn: LocalDate,
            placeName: String?,
        ): Outcome<Unit> {
            val result = runCatchingFlove { source.update(memoryId, title, happenedOn, placeName) }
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
            if (runCatchingFlove { storage.deleteMemoryPhotos(paths) } is Outcome.Failure) files.schedule(paths)
        }
    }

/** A memory event arrived (created, a side written, a photo added): the list is fetched again. */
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
