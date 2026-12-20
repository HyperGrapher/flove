package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.network.MemoriesDataSource
import com.hypergrapher.flove.core.network.StorageDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import org.json.JSONObject
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** A staged photo's file name ends with this; the image is turned into `.webp` and its journal is `.json`. */
internal const val STAGED_EXTENSION = "src"
internal const val WEBP_EXTENSION = "webp"
internal const val JOURNAL_EXTENSION = "json"

/**
 * What is known about one staged photo, written to disk after every step: the size once it is encoded, the storage
 * path once it is chosen (before the upload, so a retry reuses it), and whether the upload finished.
 */
internal data class PhotoJournal(
    val width: Int = 0,
    val height: Int = 0,
    val path: String? = null,
    val uploaded: Boolean = false,
) {
    fun toJson(): String =
        JSONObject()
            .put("width", width)
            .put("height", height)
            .put("path", path ?: JSONObject.NULL)
            .put("uploaded", uploaded)
            .toString()

    companion object {
        fun parse(text: String): PhotoJournal {
            val json = JSONObject(text)
            return PhotoJournal(
                width = json.optInt("width"),
                height = json.optInt("height"),
                path = json.optString("path").takeIf { it.isNotEmpty() && it != "null" },
                uploaded = json.optBoolean("uploaded"),
            )
        }
    }
}

/**
 * Uploads the photos staged for one memory and registers each one with the server (docs/design/01-architecture.md §7).
 * The worker only calls [run]; the steps are testable without WorkManager. Each step leaves its result on disk, so an
 * attempt that fails (no network) is resumed by the next one, and a photo is never uploaded twice under two paths.
 */
@Singleton
class MemoryPhotoUploader
    @Inject
    constructor(
        private val encoder: PhotoEncoder,
        private val storage: StorageDataSource,
        private val api: MemoriesDataSource,
        private val memories: MemoriesRepository,
    ) {
        /**
         * Uploads every photo still staged in [dir]. [onProgress] gets (done, total) for the photos of this run.
         * A failure that a retry can fix (no network, an unknown error) stops the run with that failure; a photo the
         * server will never take (the limit, a memory that was deleted, a file that is not an image) is dropped.
         */
        @Suppress("ReturnCount")
        suspend fun run(
            dir: File,
            memoryId: String,
            coupleId: String,
            onProgress: suspend (done: Int, total: Int) -> Unit,
        ): Outcome<Unit> {
            val staged = dir.listFiles { file -> file.extension == STAGED_EXTENSION }?.sortedBy { it.name }.orEmpty()
            var done = 0
            onProgress(done, staged.size)
            for (source in staged) {
                when (val step = uploadOne(source, dir, memoryId, coupleId)) {
                    is Outcome.Failure -> {
                        return Outcome.Failure(step.error)
                    }

                    is Outcome.Success -> {
                        if (step.value) done++
                        onProgress(done, staged.size)
                    }
                }
            }
            memories.refresh()
            if (dir.listFiles()?.isEmpty() != false) dir.delete()
            return Outcome.Success(Unit)
        }

        /** One photo, all the way to the server. True when it was registered, false when it was dropped. */
        @Suppress("ReturnCount")
        private suspend fun uploadOne(
            source: File,
            dir: File,
            memoryId: String,
            coupleId: String,
        ): Outcome<Boolean> {
            val stem = source.nameWithoutExtension
            val webp = File(dir, "$stem.$WEBP_EXTENSION")
            val journalFile = File(dir, "$stem.$JOURNAL_EXTENSION")
            var journal =
                if (journalFile.exists()) {
                    PhotoJournal.parse(journalFile.readText())
                } else {
                    val encoded = encoder.encode(source)
                    if (encoded == null) {
                        clean(stem, dir)
                        return Outcome.Success(false)
                    }
                    webp.writeBytes(encoded.bytes)
                    PhotoJournal(width = encoded.width, height = encoded.height).also { writeJournal(journalFile, it) }
                }
            val path =
                journal.path ?: "$coupleId/memories/$memoryId/${UUID.randomUUID()}.$WEBP_EXTENSION".also {
                    journal = journal.copy(path = it)
                    writeJournal(journalFile, journal)
                }
            if (!journal.uploaded) {
                val bytes = webp.readBytes()
                when (val uploaded = runCatchingFlove { storage.uploadMemoryPhoto(path, bytes) }) {
                    is Outcome.Failure -> {
                        return Outcome.Failure(uploaded.error)
                    }

                    is Outcome.Success -> {
                        journal = journal.copy(uploaded = true)
                        writeJournal(journalFile, journal)
                    }
                }
            }
            return when (
                val registered =
                    runCatchingFlove {
                        api.addPhoto(
                            memoryId,
                            path,
                            journal.width,
                            journal.height,
                        )
                    }
            ) {
                is Outcome.Success -> {
                    clean(stem, dir)
                    Outcome.Success(true)
                }

                is Outcome.Failure -> {
                    if (registered.error.isWorthRetrying()) return Outcome.Failure(registered.error)
                    // The server will never take this photo: its file in the bucket is removed, the photo is dropped.
                    runCatchingFlove { storage.deleteMemoryPhotos(listOf(path)) }
                    clean(stem, dir)
                    Outcome.Success(false)
                }
            }
        }

        private fun writeJournal(
            file: File,
            journal: PhotoJournal,
        ) {
            file.writeText(journal.toJson())
        }

        private fun clean(
            stem: String,
            dir: File,
        ) {
            listOf(STAGED_EXTENSION, WEBP_EXTENSION, JOURNAL_EXTENSION).forEach { File(dir, "$stem.$it").delete() }
        }
    }

/** Errors a later attempt may fix: no network, an unknown failure, a session that is not ready yet. */
internal fun FloveError.isWorthRetrying(): Boolean =
    this == FloveError.Network || this == FloveError.Unknown || this == FloveError.Unauthorized
