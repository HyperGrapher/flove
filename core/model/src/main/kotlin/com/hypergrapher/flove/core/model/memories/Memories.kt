package com.hypergrapher.flove.core.model.memories

import com.hypergrapher.flove.core.model.location.GeoPoint
import java.time.Instant
import java.time.LocalDate

/** Photos per memory: ten for everyone, thirty with Premium (docs/design/07-premium.md). */
const val FREE_PHOTO_LIMIT = 10
const val PREMIUM_PHOTO_LIMIT = 30

/** The longest title and place name a memory keeps (the server enforces the same). */
const val MEMORY_TITLE_MAX = 80
const val MEMORY_PLACE_MAX = 80

/** One shared memory of the couple: a title, the day it happened, photos and each partner's side. */
data class Memory(
    val id: String,
    val title: String,
    val happenedOn: LocalDate,
    val placeName: String?,
    /** The partner who created it; only the creator may edit, add or remove photos and delete. */
    val createdBy: String,
    val coverPhotoId: String?,
    val photos: List<MemoryPhoto>,
    val sides: List<MemorySide>,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** Where it was, when somebody picked it on the map. */
    val position: GeoPoint? = null,
    /** Its song, one of Our songs. */
    val songId: String? = null,
) {
    /** The photo shown on cards: the chosen cover, else the first photo. */
    val cover: MemoryPhoto? get() = photos.firstOrNull { it.id == coverPhotoId } ?: photos.firstOrNull()

    fun sideOf(userId: String): MemorySide? = sides.firstOrNull { it.userId == userId }
}

/**
 * The storage path of the small version (480 px) that sits next to a full photo: `{uuid}.webp` becomes `{uuid}_s.webp`
 * (review M11 M5). Grids, covers and thumbnails load it; the viewer loads the full photo.
 */
fun smallPhotoPath(path: String): String = path.removeSuffix(".webp") + "_s.webp"

/** The full photo a small path belongs to, or null when [path] is not a small path. */
fun fullPhotoPath(path: String): String? =
    path.takeIf { it.endsWith("_s.webp") }?.removeSuffix("_s.webp")?.plus(".webp")

/** A photo of a memory. [path] is the storage object in `couple-media`; the image is loaded through a signed URL. */
data class MemoryPhoto(
    val id: String,
    val memoryId: String,
    val path: String,
    val width: Int,
    val height: Int,
    val position: Int,
) {
    /** The small version's storage path (see [smallPhotoPath]). */
    val smallPath: String get() = smallPhotoPath(path)

    /** Width over height, for the photo's frame before the image has loaded. */
    val aspectRatio: Float get() = if (height > 0) width.toFloat() / height.toFloat() else 1f
}

/** One partner's side of a memory: what they remember. Each partner writes at most one. */
data class MemorySide(
    val memoryId: String,
    val userId: String,
    val body: String,
    val updatedAt: Instant,
)

/** A memory from an earlier year on today's month and day, for the Home card. */
data class OnThisDayMemory(
    val id: String,
    val title: String,
    val happenedOn: LocalDate,
    val placeName: String?,
    val coverPath: String?,
    val yearsAgo: Int,
)

/** Groups memories by the month they happened in, newest month first (the timeline's sticky headers). */
data class MemoryMonth(
    val year: Int,
    val month: java.time.Month,
    val memories: List<Memory>,
)

object MemoryGrouping {
    /** Memories are already newest first; months keep that order. */
    fun byMonth(memories: List<Memory>): List<MemoryMonth> =
        memories
            .fold(mutableListOf<MemoryMonth>()) { months, memory ->
                val year = memory.happenedOn.year
                val month = memory.happenedOn.month
                val last = months.lastOrNull()
                if (last != null && last.year == year && last.month == month) {
                    months[months.lastIndex] = last.copy(memories = last.memories + memory)
                } else {
                    months.add(MemoryMonth(year, month, listOf(memory)))
                }
                months
            }
}

/** Limits the editor and the server share: how many photos one memory may hold. */
object MemoryLimits {
    fun photos(premium: Boolean): Int = if (premium) PREMIUM_PHOTO_LIMIT else FREE_PHOTO_LIMIT
}
