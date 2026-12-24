package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.memories.smallPhotoPath
import com.hypergrapher.flove.core.network.MemoriesDataSource
import com.hypergrapher.flove.core.network.StorageDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** A staged photo's file name ends with this; the image is turned into `.webp` and its journal is `.json`. */
internal const val STAGED_EXTENSION = "src"
internal const val WEBP_EXTENSION = "webp"
internal const val JOURNAL_EXTENSION = "json"
internal const val SMALL_SUFFIX = "-small"

/**
 * What is known about one staged photo, written to disk after every step: the size once it is encoded, the storage
 * path once it is chosen (before the upload, so a retry reuses it), and whether the upload finished.
 */
internal data class PhotoJournal(
    val width: Int = 0,
    val height: Int = 0,
    val path: String? = null,
    val uploaded: Boolean = false,
    /** The small version (`{uuid}_s.webp`) is in the bucket (review M11 M5). */
    val smallUploaded: Boolean = false,
) {
    fun toJson(): String =
        JSONObject()
            .put("width", width)
            .put("height", height)
            .put("path", path ?: JSONObject.NULL)
            .put("uploaded", uploaded)
            .put("smallUploaded", smallUploaded)
            .toString()

    companion object {
        fun parse(text: String): PhotoJournal {
            val json = JSONObject(text)
            return PhotoJournal(
                width = json.optInt("width"),
                height = json.optInt("height"),
                path = json.optString("path").takeIf { it.isNotEmpty() && it != "null" },
                uploaded = json.optBoolean("uploaded"),
                smallUploaded = json.optBoolean("smallUploaded"),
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
         * A failure that a retry can fix (no network, an unknown error, a disk that is full) stops the run with that
         * failure; a photo the server will never take (the limit, a memory that was deleted, a file that is not an
         * image) is dropped. Success carries how many photos were dropped because of the limit (review M11 L3).
         */
        @Suppress("ReturnCount")
        suspend fun run(
            dir: File,
            memoryId: String,
            coupleId: String,
            onProgress: suspend (done: Int, total: Int) -> Unit,
        ): Outcome<Int> {
            val staged = dir.listFiles { file -> file.extension == STAGED_EXTENSION }?.sortedBy { it.name }.orEmpty()
            var done = 0
            var overLimit = 0
            onProgress(done, staged.size)
            for (source in staged) {
                val step =
                    try {
                        uploadOne(source, dir, memoryId, coupleId)
                    } catch (e: IOException) {
                        // A full disk or an unreadable file: the next attempt tries again.
                        android.util.Log.w("MemoryUploader", "Staged photo I/O failed: ${e.javaClass.simpleName}")
                        Outcome.Failure(FloveError.Unknown)
                    }
                when (step) {
                    is Outcome.Failure -> {
                        return Outcome.Failure(step.error)
                    }

                    is Outcome.Success -> {
                        when (step.value) {
                            Step.Registered -> done++
                            Step.OverLimit -> overLimit++
                            Step.Dropped -> Unit
                        }
                        onProgress(done, staged.size)
                    }
                }
            }
            memories.refresh()
            if (dir.listFiles()?.isEmpty() != false) dir.delete()
            return Outcome.Success(overLimit)
        }

        private enum class Step { Registered, OverLimit, Dropped }

        /** One photo, all the way to the server: registered, dropped for the limit, or dropped for another reason. */
        @Suppress("ReturnCount")
        private suspend fun uploadOne(
            source: File,
            dir: File,
            memoryId: String,
            coupleId: String,
        ): Outcome<Step> {
            val stem = source.nameWithoutExtension
            val webp = File(dir, "$stem.$WEBP_EXTENSION")
            val small = File(dir, "$stem$SMALL_SUFFIX.$WEBP_EXTENSION")
            val journalFile = File(dir, "$stem.$JOURNAL_EXTENSION")
            var journal =
                readJournal(journalFile) ?: encodeFresh(source, webp, small, journalFile)
                    ?: run {
                        clean(stem, dir)
                        return Outcome.Success(Step.Dropped)
                    }
            val path =
                journal.path ?: "$coupleId/memories/$memoryId/${UUID.randomUUID()}.$WEBP_EXTENSION".also {
                    journal = journal.copy(path = it)
                    writeJournal(journalFile, journal)
                }
            if (!journal.uploaded) {
                val bytes = webp.readBytes()
                when (val uploaded = runCatchingFlove { storage.uploadMemoryPhoto(path, bytes, overwrite = true) }) {
                    is Outcome.Failure -> {
                        return Outcome.Failure(uploaded.error)
                    }

                    is Outcome.Success -> {
                        journal = journal.copy(uploaded = true)
                        writeJournal(journalFile, journal)
                    }
                }
            }
            // The small version goes up before the photo is registered, so a photo the app shows always has one.
            if (!journal.smallUploaded) {
                val bytes = small.readBytes()
                val smallPath = smallPhotoPath(path)
                val uploaded = runCatchingFlove { storage.uploadMemoryPhoto(smallPath, bytes, overwrite = true) }
                when (uploaded) {
                    is Outcome.Failure -> {
                        return Outcome.Failure(uploaded.error)
                    }

                    is Outcome.Success -> {
                        journal = journal.copy(smallUploaded = true)
                        writeJournal(journalFile, journal)
                    }
                }
            }
            val size = journal
            return when (val registered = runCatchingFlove { api.addPhoto(memoryId, path, size.width, size.height) }) {
                is Outcome.Success -> {
                    clean(stem, dir)
                    Outcome.Success(Step.Registered)
                }

                is Outcome.Failure -> {
                    if (registered.error.isWorthRetrying()) return Outcome.Failure(registered.error)
                    // The server will never take this photo: its files in the bucket are removed, the photo is dropped.
                    runCatchingFlove { storage.deleteMemoryPhotos(listOf(path, smallPhotoPath(path))) }
                    clean(stem, dir)
                    val limit = (registered.error as? FloveError.LimitReached)?.kind == "photos"
                    Outcome.Success(if (limit) Step.OverLimit else Step.Dropped)
                }
            }
        }

        /** Encodes a staged photo and starts its journal; null when the file cannot be turned into a photo. */
        @Suppress("TooGenericExceptionCaught")
        private fun encodeFresh(
            source: File,
            webp: File,
            small: File,
            journalFile: File,
        ): PhotoJournal? {
            val encoded =
                try {
                    encoder.encode(source)
                } catch (e: Exception) {
                    android.util.Log.w("MemoryUploader", "Encoding failed: ${e.javaClass.simpleName}")
                    null
                } catch (e: OutOfMemoryError) {
                    android.util.Log.w("MemoryUploader", "Encoding ran out of memory: ${e.javaClass.simpleName}")
                    null
                } ?: return null
            webp.writeBytes(encoded.bytes)
            small.writeBytes(encoded.small)
            return PhotoJournal(width = encoded.width, height = encoded.height).also { writeJournal(journalFile, it) }
        }

        /** The journal of a photo, or null when there is none yet (or it cannot be read: the photo starts again). */
        @Suppress("TooGenericExceptionCaught")
        private fun readJournal(file: File): PhotoJournal? {
            if (!file.exists()) return null
            return try {
                PhotoJournal.parse(file.readText())
            } catch (e: org.json.JSONException) {
                android.util.Log.w("MemoryUploader", "A journal was damaged: ${e.javaClass.simpleName}")
                file.delete()
                null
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
            listOf(
                "$stem.$STAGED_EXTENSION",
                "$stem.$WEBP_EXTENSION",
                "$stem$SMALL_SUFFIX.$WEBP_EXTENSION",
                "$stem.$JOURNAL_EXTENSION",
            ).forEach { File(dir, it).delete() }
        }
    }

/** Errors a later attempt may fix: no network, an unknown failure, a session that is not ready yet. */
internal fun FloveError.isWorthRetrying(): Boolean =
    this == FloveError.Network || this == FloveError.Unknown || this == FloveError.Unauthorized
