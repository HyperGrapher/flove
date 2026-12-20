package com.hypergrapher.flove.core.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkQuery
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.network.StorageDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

private const val ROOT_DIR = "memory-uploads"
private const val WORK_PREFIX = "memory-photos:"
private const val WORK_TAG = "memory-photos"
private const val CLEANUP_WORK = "memory-photo-cleanup"
private const val CHANNEL_ID = "memory-uploads"
private const val NOTIFICATION_ID = 4101
private const val BACKOFF_SECONDS = 30L
private const val MAX_ATTEMPTS = 8
private const val FOREGROUND_AFTER_MS = 5_000L
private const val KEY_MEMORY = "memory"
private const val KEY_COUPLE = "couple"
private const val KEY_DONE = "done"
private const val KEY_TOTAL = "total"
private const val KEY_PATHS = "paths"

/** The folder that holds one memory's staged photos on this phone. */
internal fun memoryUploadDir(
    context: Context,
    memoryId: String,
): File = File(File(context.filesDir, ROOT_DIR), memoryId)

/** How far a memory's upload has got: photos done of the total, while it is queued or running. */
data class MemoryUploadProgress(
    val done: Int,
    val total: Int,
)

/** Deletes storage files later when the server has already forgotten them and the delete call failed. */
interface MemoryFileCleanup {
    fun schedule(paths: List<String>)
}

/**
 * Photos of a memory go through this phone first: the picked files are copied into app storage at Save (the picker's
 * permission ends with its screen), then one expedited background work per memory uploads them (docs/plan/M11).
 * Leaving the app or losing the network does not lose a photo: the work retries with backoff and resumes its journal.
 */
@Singleton
class MemoryUploads
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val workManager: Provider<WorkManager>,
        private val couples: CoupleRepository,
    ) : SignOutHook {
        /**
         * Copies the picked photos of [memoryId] into app storage and queues their upload. Returns how many were
         * copied; a picked file that cannot be read is skipped.
         */
        suspend fun stageAndEnqueue(
            memoryId: String,
            uris: List<Uri>,
        ): Int =
            withContext(Dispatchers.IO) {
                val coupleId =
                    couples
                        .observe()
                        .first()
                        ?.couple
                        ?.id ?: return@withContext 0
                val dir = memoryUploadDir(context, memoryId).apply { mkdirs() }
                val batch = System.currentTimeMillis()
                var staged = 0
                uris.forEachIndexed { index, uri ->
                    val file = File(dir, "%013d-%03d.$STAGED_EXTENSION".format(batch, index))
                    val copied =
                        runCatching {
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                file.outputStream().use { input.copyTo(it) }
                            } ?: error("no stream")
                        }
                    if (copied.isSuccess) staged++ else file.delete()
                }
                if (staged > 0) enqueue(memoryId, coupleId)
                staged
            }

        private fun enqueue(
            memoryId: String,
            coupleId: String,
        ) {
            val request =
                OneTimeWorkRequestBuilder<MemoryPhotoUploadWorker>()
                    .setInputData(workDataOf(KEY_MEMORY to memoryId, KEY_COUPLE to coupleId))
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .addTag(WORK_TAG)
                    .build()
            // A second batch for the same memory waits behind the first one, which then finds its own files gone.
            workManager.get().enqueueUniqueWork("$WORK_PREFIX$memoryId", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        /** The upload of a memory's photos while it is queued or running; null when nothing is pending. */
        fun progress(memoryId: String): Flow<MemoryUploadProgress?> =
            workManager
                .get()
                .getWorkInfosFlow(WorkQuery.Builder.fromUniqueWorkNames(listOf("$WORK_PREFIX$memoryId")).build())
                .map { infos ->
                    infos.lastOrNull { !it.state.isFinished }?.let { info ->
                        MemoryUploadProgress(
                            done = info.progress.getInt(KEY_DONE, 0),
                            total = info.progress.getInt(KEY_TOTAL, 0),
                        )
                    }
                }

        /** A photo belongs to whoever picked it: sign-out cancels the uploads and removes the staged files. */
        override suspend fun onUserGone() {
            workManager.get().cancelAllWorkByTag(WORK_TAG)
            withContext(Dispatchers.IO) { File(context.filesDir, ROOT_DIR).deleteRecursively() }
        }
    }

/** Storage deletes that failed are retried in the background, so a removed photo's file does not stay behind. */
@Singleton
class WorkManagerMemoryFileCleanup
    @Inject
    constructor(
        private val workManager: Provider<WorkManager>,
    ) : MemoryFileCleanup {
        override fun schedule(paths: List<String>) {
            if (paths.isEmpty()) return
            val request =
                OneTimeWorkRequestBuilder<CleanupMemoryFilesWorker>()
                    .setInputData(workDataOf(KEY_PATHS to paths.joinToString("\n")))
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                    .build()
            workManager.get().enqueueUniqueWork(CLEANUP_WORK, ExistingWorkPolicy.APPEND, request)
        }
    }

/** Uploads one memory's staged photos; the uploader does the work, this class is the WorkManager shell. */
class MemoryPhotoUploadWorker(
    context: Context,
    params: WorkerParameters,
    private val uploader: MemoryPhotoUploader,
) : CoroutineWorker(context, params) {
    override suspend fun getForegroundInfo(): ForegroundInfo = foreground(0, 0)

    override suspend fun doWork(): Result {
        val memoryId = inputData.getString(KEY_MEMORY) ?: return Result.failure()
        val coupleId = inputData.getString(KEY_COUPLE) ?: return Result.failure()
        return coroutineScope {
            var done = 0
            var total = 0
            // Expedited work shows its notification at once on Android 11 and older; from 12 on it runs quietly
            // and is promoted to a foreground notification only when the upload takes longer than five seconds.
            val promote =
                launch {
                    delay(FOREGROUND_AFTER_MS)
                    setForeground(foreground(done, total))
                }
            val outcome =
                try {
                    uploader.run(memoryUploadDir(applicationContext, memoryId), memoryId, coupleId) { d, t ->
                        done = d
                        total = t
                        setProgress(workDataOf(KEY_DONE to d, KEY_TOTAL to t))
                    }
                } finally {
                    promote.cancel()
                }
            when (outcome) {
                is Outcome.Success -> {
                    Result.success()
                }

                is Outcome.Failure -> {
                    if (outcome.error.isWorthRetrying() && runAttemptCount < MAX_ATTEMPTS) {
                        Result.retry()
                    } else {
                        Result.failure()
                    }
                }
            }
        }
    }

    private fun foreground(
        done: Int,
        total: Int,
    ): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.memory_upload_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = applicationContext.getString(R.string.memory_upload_channel_description) },
        )
        val notification =
            Notification
                .Builder(applicationContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentTitle(applicationContext.getString(R.string.memory_upload_title))
                .setContentText(applicationContext.getString(R.string.memory_upload_progress, done, total))
                .setProgress(total, done, total == 0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build()
        return ForegroundInfo(NOTIFICATION_ID, notification, foregroundType())
    }

    private fun foregroundType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
}

/** Deletes storage files that a failed call left behind; retried with backoff while the network is down. */
class CleanupMemoryFilesWorker(
    context: Context,
    params: WorkerParameters,
    private val storage: StorageDataSource,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val paths = inputData.getString(KEY_PATHS)?.split("\n")?.filter { it.isNotBlank() } ?: return Result.success()
        return when (val outcome = runCatchingFlove { storage.deleteMemoryPhotos(paths) }) {
            is Outcome.Success -> {
                Result.success()
            }

            is Outcome.Failure -> {
                if (outcome.error == FloveError.Network &&
                    runAttemptCount < MAX_ATTEMPTS
                ) {
                    Result.retry()
                } else {
                    Result.failure()
                }
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class MemoryUploadsModule {
    @Binds
    abstract fun encoder(impl: MemoryImageProcessor): PhotoEncoder

    @Binds
    abstract fun cleanup(impl: WorkManagerMemoryFileCleanup): MemoryFileCleanup
}
