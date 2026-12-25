package com.hypergrapher.flove.core.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.music.HumDraft
import com.hypergrapher.flove.core.model.music.HumNote
import com.hypergrapher.flove.core.model.music.HumProblem
import com.hypergrapher.flove.core.network.RoundsDataSource
import com.hypergrapher.flove.core.network.StorageDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Duration
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

private const val DIR = "hums"
private const val SOUND = "m4a"
private const val NOTE = "json"
private const val WORK_PREFIX = "hum:"
private const val WORK_TAG = "hum"
private const val KEY_ID = "id"
private const val BACKOFF_SECONDS = 15L
private const val MAX_ATTEMPTS = 8
private const val SESSION_WAIT_MS = 10_000L

/** A hum that was not sent within a day is forgotten. */
private val KEPT = Duration.ofDays(1)

/** A hum on its way to the partner. */
data class PendingHum(
    val draft: HumDraft,
    val problem: HumProblem,
)

/** The background queue, one work per hum. WorkManager in the app, a fake in tests. */
interface HumQueue {
    fun enqueue(id: String)

    fun cancel(id: String)

    fun cancelAll()
}

/**
 * Hums that wait on this phone until the server has them (docs/design/14-music.md 6.4): the recording and what was
 * typed lie side by side in the app's private folder. The phone chose the round's id, so every step can be repeated.
 */
@Singleton
class HumUploads
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val queue: HumQueue,
        private val source: RoundsDataSource,
        private val storage: StorageDataSource,
        private val rounds: RoundsRepository,
        private val session: SessionRepository,
        private val clock: Clock,
    ) : SignOutHook {
        private val json = Json { ignoreUnknownKeys = true }
        private val _pending = MutableStateFlow<List<PendingHum>>(emptyList())

        /** Oldest first. */
        val pending: StateFlow<List<PendingHum>> = _pending.asStateFlow()

        /** How long to wait for the stored session when WorkManager started the app; tests shorten it. */
        internal var sessionWaitMs = SESSION_WAIT_MS

        private val dir get() = File(context.filesDir, DIR)

        private fun sound(id: String) = File(dir, "$id.$SOUND")

        private fun note(id: String) = File(dir, "$id.$NOTE")

        private fun read(file: File): HumNote? =
            runCatching { json.decodeFromString(HumNote.serializer(), file.readText()) }.getOrNull()

        private fun write(note: HumNote) =
            note(note.draft.id).writeText(json.encodeToString(HumNote.serializer(), note))

        private fun notes(): List<HumNote> =
            dir
                .listFiles { file -> file.extension == NOTE }
                .orEmpty()
                .mapNotNull(::read)
                .sortedBy { it.madeAt }

        private fun publish() {
            _pending.value = notes().map { PendingHum(it.draft, it.problem) }
        }

        private fun forget(id: String) {
            sound(id).delete()
            note(id).delete()
            publish()
        }

        /** Takes the [recording] over and sends it as soon as possible. False when the file can't be kept. */
        suspend fun send(
            recording: File,
            draft: HumDraft,
        ): Boolean =
            withContext(Dispatchers.IO) {
                val owner = (session.state.value as? SessionState.SignedIn)?.userId
                val kept =
                    owner != null &&
                        runCatching {
                            dir.mkdirs()
                            recording.copyTo(sound(draft.id), overwrite = true)
                            write(HumNote(owner, draft, clock.now()))
                        }.isSuccess
                if (kept) {
                    recording.delete()
                    publish()
                    queue.enqueue(draft.id)
                }
                kept
            }

        /** After "try again", or a new week. */
        suspend fun retry(id: String) =
            withContext(Dispatchers.IO) {
                read(note(id))?.let {
                    write(it.copy(problem = HumProblem.None))
                    publish()
                    queue.enqueue(id)
                }
            }

        suspend fun discard(id: String) =
            withContext(Dispatchers.IO) {
                queue.cancel(id)
                forget(id)
            }

        /** At app start: what is older than a day goes, the rest is tried again. */
        suspend fun recover() =
            withContext(Dispatchers.IO) {
                val oldest = clock.now().minus(KEPT)
                notes().forEach { note ->
                    when {
                        note.madeAt.isBefore(oldest) -> forget(note.draft.id)
                        note.problem == HumProblem.None -> queue.enqueue(note.draft.id)
                    }
                }
                publish()
            }

        override suspend fun onUserGone() {
            queue.cancelAll()
            withContext(Dispatchers.IO) { dir.deleteRecursively() }
            _pending.value = emptyList()
        }

        /** One try of the worker. A failure that no later try can mend is noted, so the page can say it. */
        internal suspend fun upload(
            id: String,
            lastTry: Boolean = false,
        ): Outcome<Unit> =
            withContext(Dispatchers.IO) {
                val note = read(note(id)) ?: return@withContext Outcome.Success(Unit)
                val user = userId() ?: return@withContext Outcome.Failure(FloveError.Network)
                if (user != note.owner || !sound(id).exists()) {
                    forget(id)
                    return@withContext Outcome.Success(Unit)
                }
                val sent = send(note.draft)
                if (sent is Outcome.Failure) {
                    if (lastTry || !sent.error.isWorthRetrying()) {
                        val limit = sent.error is FloveError.LimitReached
                        if (note(id).exists()) {
                            write(note.copy(problem = if (limit) HumProblem.Limit else HumProblem.Failed))
                        }
                        publish()
                    }
                    return@withContext sent
                }
                rounds.refresh()
                forget(id)
                sent
            }

        /** Null while it isn't known who is signed in. */
        private suspend fun userId(): String? =
            // Default dispatcher: the wait runs on the real clock, also when tests run on virtual time.
            withContext(Dispatchers.Default) {
                withTimeoutOrNull(sessionWaitMs) {
                    (session.state.first { it !is SessionState.Unknown } as? SessionState.SignedIn)?.userId.orEmpty()
                }
            }

        private suspend fun send(draft: HumDraft): Outcome<Unit> {
            val created = runCatchingFlove { source.create(draft) }
            if (created !is Outcome.Success) return created as Outcome.Failure
            val uploaded = runCatchingFlove { storage.uploadHum(created.value, sound(draft.id).readBytes()) }
            if (uploaded is Outcome.Failure && uploaded.error == FloveError.Network) return uploaded
            // The file may be there from a try whose answer got lost; whether it is, the server knows.
            val sent = runCatchingFlove { source.send(draft.id) }
            val missing = sent is Outcome.Failure && sent.error is FloveError.Validation
            return if (missing && uploaded is Outcome.Failure) uploaded else sent
        }
    }

class HumUploadWorker(
    context: Context,
    params: WorkerParameters,
    private val uploads: HumUploads,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString(KEY_ID) ?: return Result.failure()
        val lastTry = runAttemptCount >= MAX_ATTEMPTS
        return when (val outcome = uploads.upload(id, lastTry)) {
            is Outcome.Success -> Result.success()
            is Outcome.Failure -> if (!lastTry && outcome.error.isWorthRetrying()) Result.retry() else Result.failure()
        }
    }
}

@Singleton
class WorkManagerHumQueue
    @Inject
    constructor(
        private val workManager: Provider<WorkManager>,
    ) : HumQueue {
        override fun enqueue(id: String) {
            val request =
                OneTimeWorkRequestBuilder<HumUploadWorker>()
                    .setInputData(workDataOf(KEY_ID to id))
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                    .addTag(WORK_TAG)
                    .build()
            workManager.get().enqueueUniqueWork("$WORK_PREFIX$id", ExistingWorkPolicy.KEEP, request)
        }

        override fun cancel(id: String) {
            workManager.get().cancelUniqueWork("$WORK_PREFIX$id")
        }

        override fun cancelAll() {
            workManager.get().cancelAllWorkByTag(WORK_TAG)
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class HumUploadsModule {
    @Binds
    abstract fun queue(impl: WorkManagerHumQueue): HumQueue

    @Binds
    @IntoSet
    abstract fun signOut(impl: HumUploads): SignOutHook
}
