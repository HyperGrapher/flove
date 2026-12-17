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
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.ProfilePatch
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.StorageDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

private const val AVATAR_WORK = "avatar-upload"
private const val KEY_FILE = "file"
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
    ) : AvatarPhotos {
        override suspend fun prepareAndQueue(uri: Uri): AvatarPrepareResult =
            withContext(Dispatchers.IO) {
                val bytes =
                    runCatching { processor.process(uri) }.getOrNull()
                        ?: return@withContext AvatarPrepareResult.Unreadable
                val dir = File(context.filesDir, "avatar-uploads").apply { mkdirs() }
                val file = File(dir, "${UUID.randomUUID()}.webp")
                file.writeBytes(bytes)
                val request =
                    OneTimeWorkRequestBuilder<UploadAvatarWorker>()
                        .setInputData(workDataOf(KEY_FILE to file.absolutePath))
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
        /** Uploads [file] as my avatar. Idempotent: the path comes from the file name, so a retry overwrites. */
        @Suppress("ReturnCount")
        suspend fun upload(file: File): Outcome<Unit> {
            val userId =
                (session.state.value as? SessionState.SignedIn)?.userId
                    ?: return Outcome.Failure(FloveError.Unauthorized)
            if (!file.exists()) return Outcome.Success(Unit)
            val path = "$userId/${file.nameWithoutExtension}.webp"
            val previous = profiles.observeMe().first()?.avatarPath
            val uploaded = runCatchingFlove { storage.uploadAvatar(path, file.readBytes()) }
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
        return when (val outcome = uploader.upload(File(path))) {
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
    ) : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters,
        ) = if (workerClassName == UploadAvatarWorker::class.java.name) {
            UploadAvatarWorker(appContext, workerParameters, uploader.get())
        } else {
            null
        }
    }
