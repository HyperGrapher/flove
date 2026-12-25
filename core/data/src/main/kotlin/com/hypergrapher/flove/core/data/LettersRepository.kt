package com.hypergrapher.flove.core.data

import android.content.Context
import android.net.Uri
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.LettersDao
import com.hypergrapher.flove.core.database.toEntity
import com.hypergrapher.flove.core.database.toModel
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.letters.Letter
import com.hypergrapher.flove.core.model.letters.LetterBody
import com.hypergrapher.flove.core.model.letters.LetterOccasion
import com.hypergrapher.flove.core.model.music.SongPick
import com.hypergrapher.flove.core.network.LettersDataSource
import com.hypergrapher.flove.core.network.StorageDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/** What the Writer hands over to seal a letter: a new one, or the draft being finished. */
data class LetterDraft(
    /** The draft being finished, or null for a new letter. */
    val letterId: String?,
    val occasion: LetterOccasion,
    val title: String,
    val body: String,
    val openAt: Instant?,
    /** A new photo, encoded (WebP bytes), or null. */
    val newPhoto: ByteArray?,
    /** The photo a draft already has and keeps (null when there is none or it was removed). */
    val keptPhotoPath: String?,
    /**
     * The photo the draft had when it was loaded. When the draft ends up with another photo or none, the old object is
     * removed from storage (L11) and the server clears the photo (M1).
     */
    val originalPhotoPath: String? = null,
    /** The song as it was chosen; null leaves what the draft has. */
    val song: SongPick? = null,
)

/**
 * What a save or a seal ended with. A failed seal still returns the draft's id and photo path (H3): the Writer keeps
 * them, so a retry updates the same draft and does not upload the photo again.
 */
data class SealOutcome(
    val letterId: String?,
    val photoPath: String?,
    val result: Outcome<Unit>,
    /** True when the text and photo reached the draft on the server (a failure after that is the seal's). */
    val saved: Boolean = false,
)

/**
 * The Open When letters (docs/design/02-backend.md 4.8). Room holds the list the screens show; a refresh replaces it
 * with `letter_list`. Writes go to the functions and then refresh, so the screens show the server's answer. Texts are
 * read on demand and never cached.
 */
@Singleton
class LettersRepository
    @Inject
    constructor(
        private val source: LettersDataSource,
        private val storage: StorageDataSource,
        private val encoder: PhotoEncoder,
        private val dao: LettersDao,
        private val session: SessionRepository,
        private val couples: CoupleRepository,
        questions: QuestionsRepository,
        @ApplicationContext private val context: Context,
        @ApplicationScope scope: CoroutineScope,
    ) {
        /** Every letter the caller may see, as Room has it (newest first). */
        val letters: Flow<List<Letter>> = dao.observeAll().map { rows -> rows.map { it.toModel() } }

        /** Fires when a thread message may have arrived, so an open letter fetches its thread again (L8). */
        val threadChanges: Flow<Unit> = questions.changes

        /** Letters to [me] that are delivered and not opened yet (the feed's Needs you rule for delivered rows). */
        fun observeDeliveredToIds(me: String): Flow<Set<String>> =
            dao.observeDeliveredToIds(me).map { it.toSet() }.distinctUntilChanged()

        private val loadedState = MutableStateFlow(false)

        /** True once the list was fetched (or known from Room). Before that the screens show a placeholder. */
        val loaded: StateFlow<Boolean> = loadedState.asStateFlow()

        // One refresh at a time; calls that arrive while one runs wait for the next run, which covers them all.
        private val refreshLock = Mutex()
        private val refreshRequests = AtomicLong(0)
        private var refreshServed = 0L
        private var lastResult: Outcome<Unit> = Outcome.Success(Unit)

        init {
            scope.launch {
                session.state
                    .map { it is SessionState.SignedIn }
                    .distinctUntilChanged()
                    .collect { signedIn -> if (!signedIn) loadedState.value = false }
            }
        }

        private fun me(): String? = (session.state.value as? SessionState.SignedIn)?.userId

        /** Fetches the list. A partner's seal, delivery or open is an event; the sync actions call this. */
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
            val user = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            return when (val list = runCatchingFlove { source.list() }) {
                is Outcome.Failure -> {
                    Outcome.Failure(list.error)
                }

                is Outcome.Success -> {
                    val written =
                        dao.replaceAllIf(
                            stillCurrent = { me() == user },
                            rows = list.value.map { it.toEntity() },
                        )
                    if (!written) return Outcome.Failure(FloveError.Unauthorized)
                    loadedState.value = true
                    Outcome.Success(Unit)
                }
            }
        }

        /**
         * Seals a letter: a new photo is uploaded first, then the draft is created or updated, and then it is sealed.
         * A draft that is left unsealed (for example at the limit) stays in "From you" to be finished later.
         */
        suspend fun seal(draft: LetterDraft): SealOutcome {
            val saved = save(draft, refreshAfter = false)
            val id = saved.letterId
            if (id == null || saved.result is Outcome.Failure) return saved
            val sealed = runCatchingFlove { source.seal(id) }
            refresh()
            return saved.copy(result = sealed)
        }

        /** Saves the text, time and photo as a draft without sealing it ("Save as draft", the Writer's Back). */
        suspend fun save(
            draft: LetterDraft,
            refreshAfter: Boolean = true,
        ): SealOutcome {
            val coupleId =
                couples
                    .observe()
                    .first()
                    ?.couple
                    ?.id
            val outcome =
                if (coupleId == null) {
                    SealOutcome(draft.letterId, draft.keptPhotoPath, Outcome.Failure(FloveError.NotPaired))
                } else {
                    saveDraft(coupleId, draft)
                }
            if (refreshAfter) refresh()
            return outcome
        }

        /** Uploads the new photo (if any), then creates or updates the draft. */
        private suspend fun saveDraft(
            coupleId: String,
            draft: LetterDraft,
        ): SealOutcome {
            val uploaded = draft.newPhoto?.let { bytes -> uploadPhoto(coupleId, bytes) }
            if (uploaded is Outcome.Failure) {
                return SealOutcome(draft.letterId, draft.keptPhotoPath, Outcome.Failure(uploaded.error))
            }
            val photoPath = (uploaded as? Outcome.Success)?.value ?: draft.keptPhotoPath
            val id =
                draft.letterId ?: when (
                    val created =
                        runCatchingFlove {
                            source.createDraft(draft.occasion.key, draft.title, draft.body, draft.openAt, draft.song)
                        }
                ) {
                    is Outcome.Failure -> return SealOutcome(null, photoPath, Outcome.Failure(created.error))
                    is Outcome.Success -> created.value
                }
            val clearPhoto = draft.originalPhotoPath != null && photoPath == null
            val needsUpdate = draft.letterId != null || photoPath != null
            val updated =
                if (needsUpdate) {
                    runCatchingFlove {
                        source.updateDraft(
                            id,
                            draft.title,
                            draft.body,
                            draft.openAt,
                            photoPath,
                            clearPhoto,
                            draft.song,
                        )
                    }
                } else {
                    Outcome.Success(Unit)
                }
            if (updated is Outcome.Success) removeReplacedPhoto(draft.originalPhotoPath, photoPath)
            return SealOutcome(id, photoPath, updated, saved = updated is Outcome.Success)
        }

        /** L11: the object of a photo the draft no longer has goes; a failure leaves it for the cleanup job (M21). */
        private suspend fun removeReplacedPhoto(
            original: String?,
            now: String?,
        ) {
            if (original != null && original != now) runCatchingFlove { storage.deleteLetterPhotos(listOf(original)) }
        }

        /** Deletes a draft (M8). Its photo object goes too. */
        suspend fun deleteDraft(letterId: String): Outcome<Unit> {
            val deleted = runCatchingFlove { source.deleteDraft(letterId) }
            val result =
                when (deleted) {
                    is Outcome.Failure -> {
                        Outcome.Failure(deleted.error)
                    }

                    is Outcome.Success -> {
                        deleted.value?.let { path -> runCatchingFlove { storage.deleteLetterPhotos(listOf(path)) } }
                        Outcome.Success(Unit)
                    }
                }
            refresh()
            return result
        }

        private suspend fun uploadPhoto(
            coupleId: String,
            bytes: ByteArray,
        ): Outcome<String> {
            val path = "$coupleId/letters/${UUID.randomUUID()}.$WEBP"
            return when (val uploaded = runCatchingFlove { storage.uploadLetterPhoto(path, bytes) }) {
                is Outcome.Failure -> Outcome.Failure(uploaded.error)
                is Outcome.Success -> Outcome.Success(path)
            }
        }

        /** The receiver opens a letter: the server delivers it if it is due, then marks it opened. */
        suspend fun open(letterId: String): Outcome<Unit> {
            val result = runCatchingFlove { source.open(letterId) }
            refresh()
            return result
        }

        /** The text and photo of a letter. Null when the server does not hand them out yet (not delivered). */
        suspend fun body(letterId: String): Outcome<LetterBody?> = runCatchingFlove { source.body(letterId) }

        /** The thread under a letter, oldest first. */
        suspend fun thread(letterId: String): Outcome<List<ThreadMessage>> =
            runCatchingFlove { source.thread(letterId) }

        /** Posts a thread message under a delivered or opened letter. */
        suspend fun postMessage(
            letterId: String,
            body: String,
        ): Outcome<ThreadMessage> {
            val user = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            return runCatchingFlove { source.postMessage(letterId, user, body) }
        }

        /** Marks the letter's thread read for me, so its unread messages stop being Needs you. */
        suspend fun markRead(letterId: String) {
            runCatchingFlove { source.markRead(letterId) }
        }

        /**
         * Reads a picked photo and encodes it for upload (WebP, the long side capped). Null when the file cannot be
         * read or is not an image. The original is copied to app storage first, because the encoder reads a file.
         */
        suspend fun encodePhoto(uri: Uri): ByteArray? =
            withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, LETTER_PHOTO_DIR).apply { mkdirs() }
                val original = File(dir, "${UUID.randomUUID()}.src")
                try {
                    val copied =
                        runCatching {
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                original.outputStream().use { input.copyTo(it) }
                            } ?: error("no stream")
                        }
                    if (copied.isFailure) return@withContext null
                    encoder.encode(original)?.bytes
                } finally {
                    original.delete()
                }
            }

        /**
         * Keeps an encoded photo in app storage, so the Writer still has it when the app was stopped and the picker's
         * temporary access to the original is gone (C1). Returns the file's path.
         */
        suspend fun stashPhoto(bytes: ByteArray): String =
            withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, STASH_DIR).apply { mkdirs() }
                File(dir, "${UUID.randomUUID()}.$WEBP").also { it.writeBytes(bytes) }.absolutePath
            }

        /** The bytes of a stashed photo, or null when the file is gone (the cache was cleared). */
        suspend fun readStashedPhoto(path: String): ByteArray? =
            withContext(Dispatchers.IO) {
                val file = File(path)
                if (file.parentFile?.name == STASH_DIR &&
                    file.isFile
                ) {
                    runCatching { file.readBytes() }.getOrNull()
                } else {
                    null
                }
            }

        /** Removes a stashed photo once the letter is sealed, saved or discarded. */
        suspend fun discardStashedPhoto(path: String) {
            withContext(Dispatchers.IO) {
                val file = File(path)
                if (file.parentFile?.name == STASH_DIR) file.delete()
            }
        }

        private companion object {
            const val WEBP = "webp"
            const val LETTER_PHOTO_DIR = "letter-photos"
            const val STASH_DIR = "letter-drafts"
        }
    }

/** A letter event arrived (sealed, delivered, opened): the list is fetched again. */
@Singleton
class LetterSyncAction
    @Inject
    constructor(
        private val letters: LettersRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) {
            letters.refresh()
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class LetterSyncModule {
    @Binds
    @IntoMap
    @StringKey("letter_sealed")
    abstract fun sealed(impl: LetterSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("letter_delivered")
    abstract fun delivered(impl: LetterSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("letter_opened")
    abstract fun opened(impl: LetterSyncAction): SyncAction
}
