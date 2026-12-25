package com.hypergrapher.flove.core.data

import android.content.Context
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.FloveLog
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.ProfilePatch
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.StorageDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

private const val AVATAR_WORK = "avatar-upload"
private const val KEY_FILE = "file"
private const val KEY_OWNER = "owner"
private const val UPLOAD_DIR = "avatar-uploads"
private const val SESSION_WAIT_MS = 10_000L
private const val MAX_ATTEMPTS = 8
private const val BACKOFF_SECONDS = 30L

/** The reason an avatar could not be prepared; the upload itself is retried in the background. */
sealed interface AvatarPrepareResult {
    /** The photo is ready on this phone ([file]) and queued for upload. */
    data class Queued(
        val file: File,
    ) : AvatarPrepareResult

    data object Unreadable : AvatarPrepareResult
}

/** What onboarding needs from the avatar pipeline; fakes stand in for it in tests. */
interface AvatarPhotos {
    suspend fun prepareAndQueue(uri: Uri): AvatarPrepareResult
}

/**
 * Photo → small WebP file on the phone → background upload that survives a closed app and a bad connection
 * (WorkManager), then the profile's `avatar_path` points at it and the previous picture is deleted.
 */
@Singleton
class AvatarUploads
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val processor: AvatarImageProcessor,
        private val workManager: Provider<WorkManager>,
        private val session: SessionRepository,
    ) : AvatarPhotos,
        SignOutHook {
        /** A queued photo belongs to whoever picked it: after a sign-out it is cancelled and its file removed (H4). */
        override suspend fun onUserGone() {
            workManager.get().cancelUniqueWork(AVATAR_WORK)
            withContext(Dispatchers.IO) { File(context.filesDir, UPLOAD_DIR).deleteRecursively() }
        }

        override suspend fun prepareAndQueue(uri: Uri): AvatarPrepareResult =
            withContext(Dispatchers.IO) {
                val owner =
                    (session.state.value as? SessionState.SignedIn)?.userId
                        ?: return@withContext AvatarPrepareResult.Unreadable
                val bytes =
                    runCatching { processor.process(uri) }
                        // The kind of error only: an address or a file name could say something about the person.
                        .onFailure { FloveLog.w("avatar", "photo not read: ${it.javaClass.simpleName}") }
                        .getOrNull()
                        ?: return@withContext AvatarPrepareResult.Unreadable
                val dir = File(context.filesDir, UPLOAD_DIR).apply { mkdirs() }
                val file = File(dir, "${UUID.randomUUID()}.webp")
                file.writeBytes(bytes)
                // A newer photo replaces one that is still waiting: its file is no longer needed (review L20).
                dir.listFiles()?.filter { it != file }?.forEach { it.delete() }
                val request =
                    OneTimeWorkRequestBuilder<UploadAvatarWorker>()
                        .setInputData(workDataOf(KEY_FILE to file.absolutePath, KEY_OWNER to owner))
                        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                        .build()
                // A newer photo replaces one that is still waiting for its upload.
                workManager.get().enqueueUniqueWork(AVATAR_WORK, ExistingWorkPolicy.REPLACE, request)
                AvatarPrepareResult.Queued(file)
            }
    }

/** Does the upload; the worker below only calls this, so the logic is testable without WorkManager. */
@Singleton
class AvatarUploader
    @Inject
    constructor(
        private val session: SessionRepository,
        private val profiles: ProfileRepository,
        private val storage: StorageDataSource,
    ) {
        /** How long to wait for the stored session to load; tests shorten it. */
        internal var sessionWaitMs = SESSION_WAIT_MS

        /**
         * Uploads [file] as the avatar of [owner]. Idempotent: the path comes from the file name, so a retry
         * overwrites.
         * When WorkManager starts the process just for this, the stored session is still loading: wait for it, and
         * ask for a retry (a network failure) if it is not known yet (H5). A photo of somebody else is dropped (H4).
         */
        @Suppress("ReturnCount")
        suspend fun upload(
            file: File,
            owner: String,
        ): Outcome<Unit> {
            // Default dispatcher: the wait runs on the real clock, also when tests run on virtual time.
            val known =
                withContext(Dispatchers.Default) {
                    withTimeoutOrNull(sessionWaitMs) { session.state.first { it !is SessionState.Unknown } }
                }
            val userId =
                when (known) {
                    null, SessionState.Unknown -> return Outcome.Failure(FloveError.Network)
                    SessionState.SignedOut -> return Outcome.Failure(FloveError.Unauthorized)
                    is SessionState.SignedIn -> known.userId
                }
            if (userId != owner) {
                file.delete()
                return Outcome.Failure(FloveError.Unauthorized)
            }
            if (!file.exists()) return Outcome.Success(Unit)
            val path = "$userId/${file.nameWithoutExtension}.webp"
            val previous = profiles.observeMe().first()?.avatarPath
            val uploaded = runCatchingFlove { storage.uploadAvatar(path, file.readBytes(), overwrite = true) }
            if (uploaded is Outcome.Failure) return uploaded
            val saved = profiles.updateMe(ProfilePatch(avatarPath = path))
            if (saved is Outcome.Failure) return saved
            if (previous != null && previous != path) runCatchingFlove { storage.deleteAvatar(previous) }
            file.delete()
            return Outcome.Success(Unit)
        }
    }

class UploadAvatarWorker(
    context: Context,
    params: WorkerParameters,
    private val uploader: AvatarUploader,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val path = inputData.getString(KEY_FILE) ?: return Result.failure()
        val owner = inputData.getString(KEY_OWNER) ?: return Result.failure()
        return when (val outcome = uploader.upload(File(path), owner)) {
            is Outcome.Success -> {
                Result.success()
            }

            is Outcome.Failure -> {
                when {
                    outcome.error == FloveError.Network && runAttemptCount < MAX_ATTEMPTS -> Result.retry()
                    outcome.error == FloveError.Unknown && runAttemptCount < MAX_ATTEMPTS -> Result.retry()
                    else -> Result.failure()
                }
            }
        }
    }
}

/** Gives workers their dependencies; the app registers it in its WorkManager configuration. */
@Singleton
class FloveWorkerFactory
    @Inject
    constructor(
        private val uploader: Provider<AvatarUploader>,
        private val sync: Provider<SyncDispatcher>,
        private val memoryUploader: Provider<MemoryPhotoUploader>,
        private val storage: Provider<StorageDataSource>,
        private val session: Provider<SessionRepository>,
        private val widgets: Provider<Set<@JvmSuppressWildcards WidgetUpdater>>,
        private val hums: Provider<HumUploads>,
    ) : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters,
        ) = when (workerClassName) {
            UploadAvatarWorker::class.java.name -> {
                UploadAvatarWorker(appContext, workerParameters, uploader.get())
            }

            SyncWorker::class.java.name -> {
                SyncWorker(appContext, workerParameters, sync.get(), session.get(), widgets.get())
            }

            MemoryPhotoUploadWorker::class.java.name -> {
                MemoryPhotoUploadWorker(appContext, workerParameters, memoryUploader.get())
            }

            CleanupMemoryFilesWorker::class.java.name -> {
                CleanupMemoryFilesWorker(appContext, workerParameters, storage.get())
            }

            HumUploadWorker::class.java.name -> {
                HumUploadWorker(appContext, workerParameters, hums.get())
            }

            else -> {
                null
            }
        }
    }
