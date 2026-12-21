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
import com.hypergrapher.flove.core.model.letters.LetterSections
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
        @ApplicationContext private val context: Context,
        @ApplicationScope scope: CoroutineScope,
    ) {
        /** Every letter the caller may see, as Room has it (newest first). */
        val letters: Flow<List<Letter>> = dao.observeAll().map { rows -> rows.map { it.toModel() } }

        /** The letters the phone knows are opened (the feed's Needs you for delivered rows). */
        fun observeOpenedIds(): Flow<Set<String>> = dao.observeOpenedIds().map { it.toSet() }.distinctUntilChanged()

        /** Letters to me that I have not opened: the Us tile's count. */
        fun observeWaitingForMe(me: String): Flow<Int> =
            letters.map { LetterSections.waitingForMe(it, me) }.distinctUntilChanged()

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
         * Returns the letter's id.
         */
        suspend fun seal(draft: LetterDraft): Outcome<String> {
            val coupleId =
                couples
                    .observe()
                    .first()
                    ?.couple
                    ?.id ?: return Outcome.Failure(FloveError.NotPaired)
            val id =
                when (val saved = saveDraft(coupleId, draft)) {
                    is Outcome.Failure -> return saved
                    is Outcome.Success -> saved.value
                }
            val sealed = runCatchingFlove { source.seal(id) }
            refresh()
            return when (sealed) {
                is Outcome.Failure -> Outcome.Failure(sealed.error)
                is Outcome.Success -> Outcome.Success(id)
            }
        }

        /** Uploads the new photo (if any), then creates or updates the draft. Returns the letter id. */
        private suspend fun saveDraft(
            coupleId: String,
            draft: LetterDraft,
        ): Outcome<String> {
            val uploaded = draft.newPhoto?.let { bytes -> uploadPhoto(coupleId, bytes) }
            if (uploaded is Outcome.Failure) return Outcome.Failure(uploaded.error)
            val photoPath = (uploaded as? Outcome.Success)?.value ?: draft.keptPhotoPath
            val id =
                draft.letterId ?: when (
                    val created =
                        runCatchingFlove {
                            source.createDraft(draft.occasion.key, draft.title, draft.body, draft.openAt)
                        }
                ) {
                    is Outcome.Failure -> return Outcome.Failure(created.error)
                    is Outcome.Success -> created.value
                }
            val updated =
                if (draft.letterId != null || photoPath != null) {
                    runCatchingFlove { source.updateDraft(id, draft.title, draft.body, draft.openAt, photoPath) }
                } else {
                    Outcome.Success(Unit)
                }
            return when (updated) {
                is Outcome.Failure -> Outcome.Failure(updated.error)
                is Outcome.Success -> Outcome.Success(id)
            }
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

        private companion object {
            const val WEBP = "webp"
            const val LETTER_PHOTO_DIR = "letter-photos"
        }
    }

/** A letter event arrived (sealed, delivered, opened): the list is fetched again. */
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
