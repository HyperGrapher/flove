package com.hypergrapher.flove.core.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.util.Log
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

private const val TAG = "MemoryUploads"
private const val ROOT_DIR = "memory-uploads"
private const val NOTICE_DIR = "memory-notices"
private const val PICKS_DIR = "memory-picks"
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

private fun noticeFile(
    context: Context,
    memoryId: String,
): File = File(File(context.filesDir, NOTICE_DIR), memoryId)

/** True when the folder still holds a photo that was not uploaded. */
private fun File.hasStagedPhotos(): Boolean =
    listFiles { file -> file.extension == STAGED_EXTENSION }?.isNotEmpty() == true

/** How far a memory's upload has got: photos done of the total, while it is queued or running. */
data class MemoryUploadProgress(
    val done: Int,
    val total: Int,
)

/** Deletes storage files later when the server has already forgotten them and the delete call failed. */
interface MemoryFileCleanup {
    fun schedule(paths: List<String>)
}

/** The background queue of the uploads, one work per memory. WorkManager in the app, a fake in tests. */
interface MemoryUploadQueue {
    /**
     * Queues the upload of [memoryId]'s staged photos. [behindRunning] puts a new batch behind work that is running;
     * otherwise a pending work is kept and a finished one is replaced (a retry).
     */
    fun enqueue(
        memoryId: String,
        coupleId: String,
        behindRunning: Boolean,
    )

    /** The upload of a memory while it is queued or running; null when nothing is pending. */
    fun progress(memoryId: String): Flow<MemoryUploadProgress?>

    fun cancelAll()
}

/**
 * Photos of a memory go through this phone first: the picked files are copied into app storage at Save (the picker's
 * permission ends with its screen), then one expedited background work per memory uploads them (docs/plan/M11).
 * Leaving the app or losing the network does not lose a photo: the work retries with backoff and resumes its journal.
 * A work that ends for good leaves its files; they are queued again at app start ([recover]) or by "Try again".
 */
@Singleton
class MemoryUploads
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val queue: MemoryUploadQueue,
        private val couples: CoupleRepository,
        private val memories: MemoriesRepository,
    ) : SignOutHook {
        private val noticeVersion = MutableStateFlow(0)

        /**
         * Copies the picked photos of [memoryId] into app storage and queues their upload. Returns how many were
         * copied; a picked file that cannot be read is skipped.
         */
        suspend fun stageAndEnqueue(
            memoryId: String,
            uris: List<Uri>,
        ): Int =
            withContext(Dispatchers.IO) {
                val coupleId = coupleId() ?: return@withContext 0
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
                // A new batch waits behind the running one, which then finds its own files gone.
                if (staged > 0) queue.enqueue(memoryId, coupleId, behindRunning = true)
                staged
            }

        /**
         * Copies a picked photo into app storage and returns the copy's address (C1): the picker's access to the
         * original ends with the app process, but the editor's form must survive that. Null when it cannot be read.
         */
        suspend fun keepCopy(uri: Uri): Uri? =
            withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, PICKS_DIR).apply { mkdirs() }
                val file = File(dir, "${java.util.UUID.randomUUID()}.pick")
                val copied =
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            file.outputStream().use { input.copyTo(it) }
                        } ?: error("no stream")
                    }
                if (copied.isSuccess) {
                    Uri.fromFile(file)
                } else {
                    file.delete()
                    null
                }
            }

        /** Removes the copies [keepCopy] made once they are staged, discarded or removed from the form. */
        suspend fun forgetCopies(uris: List<Uri>) {
            withContext(Dispatchers.IO) {
                uris.forEach { uri ->
                    val file = uri.path?.let(::File)
                    if (uri.scheme == "file" && file?.parentFile?.name == PICKS_DIR) file.delete()
                }
            }
        }

        private suspend fun coupleId(): String? =
            couples
                .observe()
                .first()
                ?.couple
                ?.id

        /** Photos of [memoryId] that are on this phone and not on the server yet; the editor counts them (L3). */
        fun stagedCount(memoryId: String): Int =
            memoryUploadDir(context, memoryId)
                .listFiles { file -> file.extension == STAGED_EXTENSION }
                ?.size ?: 0

        /** The upload of a memory's photos while it is queued or running; null when nothing is pending. */
        fun progress(memoryId: String): Flow<MemoryUploadProgress?> = queue.progress(memoryId)

        /**
         * True when photos of the memory wait on this phone and no work will upload them (it ended for good, or the app
         * was killed before it ran): the detail offers "Try again" (review M11 M1).
         */
        fun stalled(memoryId: String): Flow<Boolean> =
            queue
                .progress(memoryId)
                .map { it == null && memoryUploadDir(context, memoryId).hasStagedPhotos() }
                .distinctUntilChanged()

        /** Queues the upload of a memory's staged photos again. */
        suspend fun retry(memoryId: String) {
            val coupleId = coupleId() ?: return
            queue.enqueue(memoryId, coupleId, behindRunning = false)
        }

        /**
         * At app start: every folder with staged photos whose memory is in my list is queued again; the folder of a
         * memory that is gone (after the list was fetched anew) is deleted.
         */
        suspend fun recover() {
            val folders =
                withContext(Dispatchers.IO) {
                    File(context.filesDir, ROOT_DIR)
                        .listFiles { file -> file.isDirectory }
                        ?.filter { dir -> dir.hasStagedPhotos().also { if (!it) dir.deleteRecursively() } }
                        .orEmpty()
                }
            if (folders.isEmpty()) return
            val coupleId = coupleId() ?: return
            var known = memories.memories.first().mapTo(mutableSetOf()) { it.id }
            var listIsCurrent = false
            // The cached list may be older than the memory (or empty on a new install): look at the server's once.
            if (folders.any { it.name !in known } && memories.refresh() is Outcome.Success) {
                known = memories.memories.first().mapTo(mutableSetOf()) { it.id }
                listIsCurrent = true
            }
            folders.forEach { folder ->
                when {
                    folder.name in known -> {
                        queue.enqueue(folder.name, coupleId, behindRunning = false)
                    }

                    listIsCurrent -> {
                        withContext(Dispatchers.IO) { folder.deleteRecursively() }
                    }
                }
            }
        }

        /** How many photos of the memory the server refused because of the limit, until the person has seen it. */
        fun limitNotice(memoryId: String): Flow<Int> =
            combine(queue.progress(memoryId), noticeVersion) { _, _ ->
                noticeFile(context, memoryId)
                    .takeIf { it.exists() }
                    ?.readText()
                    ?.trim()
                    ?.toIntOrNull() ?: 0
            }.distinctUntilChanged()

        fun dismissLimitNotice(memoryId: String) {
            noticeFile(context, memoryId).delete()
            noticeVersion.value++
        }

        /** A photo belongs to whoever picked it: sign-out cancels the uploads and removes the staged files. */
        override suspend fun onUserGone() {
            queue.cancelAll()
            withContext(Dispatchers.IO) {
                File(context.filesDir, ROOT_DIR).deleteRecursively()
                File(context.filesDir, NOTICE_DIR).deleteRecursively()
            }
        }
    }

/** The WorkManager side of [MemoryUploadQueue]. */
@Singleton
class WorkManagerMemoryUploadQueue
    @Inject
    constructor(
        private val workManager: Provider<WorkManager>,
    ) : MemoryUploadQueue {
        override fun enqueue(
            memoryId: String,
            coupleId: String,
            behindRunning: Boolean,
        ) {
            val request =
                OneTimeWorkRequestBuilder<MemoryPhotoUploadWorker>()
                    .setInputData(workDataOf(KEY_MEMORY to memoryId, KEY_COUPLE to coupleId))
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .addTag(WORK_TAG)
                    .build()
            val policy = if (behindRunning) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP
            workManager.get().enqueueUniqueWork("$WORK_PREFIX$memoryId", policy, request)
        }

        override fun progress(memoryId: String): Flow<MemoryUploadProgress?> =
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

        override fun cancelAll() {
            workManager.get().cancelAllWorkByTag(WORK_TAG)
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
                    // Tagged so that sign-out cancels it: the next account must not inherit these deletes (M8).
                    .addTag(WORK_TAG)
                    .build()
            workManager.get().enqueueUniqueWork(CLEANUP_WORK, ExistingWorkPolicy.APPEND, request)
        }
    }

/** How one run of the upload work ended: done, to be tried again later, or given up. */
internal enum class UploadResult { Success, Retry, Failure }

internal data class UploadVerdict(
    val result: UploadResult,
    /** Photos the server refused because of the limit (shown to the person as a note). */
    val overLimit: Int = 0,
)

/**
 * The logic of [MemoryPhotoUploadWorker] without WorkManager. Expedited work shows its notification at once on Android
 * 11 and older; from 12 on it runs quietly and is promoted to a foreground notification only when the upload takes
 * longer than [foregroundAfterMs]. That promotion is a nicety: when it throws (the app is in the background on
 * Android 12+, the service type is missing) the upload goes on without a notification, it never ends the upload
 * (review M11 H1). An unexpected exception from the upload is a retry until the attempts run out, not a final failure.
 */
@Suppress("TooGenericExceptionCaught")
internal suspend fun runUploadWork(
    attempt: Int,
    foregroundAfterMs: Long = FOREGROUND_AFTER_MS,
    promote: suspend (done: Int, total: Int) -> Unit,
    upload: suspend (report: suspend (done: Int, total: Int) -> Unit) -> Outcome<Int>,
): UploadVerdict =
    supervisorScope {
        var done = 0
        var total = 0
        val promotion =
            launch {
                delay(foregroundAfterMs)
                try {
                    promote(done, total)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "No foreground notification for the upload: ${e.javaClass.simpleName}")
                }
            }
        val outcome =
            try {
                upload { d, t ->
                    done = d
                    total = t
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "The upload threw: ${e.javaClass.simpleName}")
                null
            } finally {
                promotion.cancel()
            }
        val canRetry = attempt < MAX_ATTEMPTS
        when (outcome) {
            is Outcome.Success -> {
                UploadVerdict(UploadResult.Success, outcome.value)
            }

            is Outcome.Failure -> {
                UploadVerdict(
                    if (outcome.error.isWorthRetrying() &&
                        canRetry
                    ) {
                        UploadResult.Retry
                    } else {
                        UploadResult.Failure
                    },
                )
            }

            null -> {
                UploadVerdict(if (canRetry) UploadResult.Retry else UploadResult.Failure)
            }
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
        val verdict =
            runUploadWork(
                attempt = runAttemptCount,
                promote = { done, total -> setForeground(foreground(done, total)) },
            ) { report ->
                uploader.run(memoryUploadDir(applicationContext, memoryId), memoryId, coupleId) { done, total ->
                    report(done, total)
                    setProgress(workDataOf(KEY_DONE to done, KEY_TOTAL to total))
                }
            }
        return when (verdict.result) {
            UploadResult.Success -> {
                if (verdict.overLimit > 0) recordLimitNotice(applicationContext, memoryId, verdict.overLimit)
                Result.success()
            }

            UploadResult.Retry -> {
                Result.retry()
            }

            UploadResult.Failure -> {
                Result.failure()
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

/** Remembers that photos did not fit the limit, so the memory's screen can tell the person (review M11 L3). */
private fun recordLimitNotice(
    context: Context,
    memoryId: String,
    count: Int,
) {
    val file = noticeFile(context, memoryId)
    file.parentFile?.mkdirs()
    val before =
        file
            .takeIf { it.exists() }
            ?.readText()
            ?.trim()
            ?.toIntOrNull() ?: 0
    file.writeText((before + count).toString())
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

    @Binds
    abstract fun queue(impl: WorkManagerMemoryUploadQueue): MemoryUploadQueue
}
