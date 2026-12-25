package com.hypergrapher.flove.core.database

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.MemoryPhoto
import com.hypergrapher.flove.core.model.memories.MemorySide
import java.time.LocalDate

/**
 * M11: a shared memory, cached from `list_memories` (docs/design/02-backend.md 4.7). The server is the truth; the
 * phone replaces the whole list on every refresh, so rows never go stale.
 */
@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey val id: String,
    val title: String,
    /** The day it happened, `yyyy-MM-dd`. */
    val happenedOn: String,
    val placeName: String?,
    val createdBy: String,
    val coverPhotoId: String?,
    /** Epoch microseconds, like the feed (the server's precision). */
    val createdAt: Long,
    val updatedAt: Long,
    /** M20: where it was, for the map; both or neither. */
    val lat: Double? = null,
    val lng: Double? = null,
    val songId: String? = null,
)

@Entity(
    tableName = "memory_photos",
    foreignKeys = [
        ForeignKey(
            entity = MemoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["memoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("memoryId")],
)
data class MemoryPhotoEntity(
    @PrimaryKey val id: String,
    val memoryId: String,
    val path: String,
    val width: Int,
    val height: Int,
    val position: Int,
)

@Entity(
    tableName = "memory_sides",
    primaryKeys = ["memoryId", "userId"],
    foreignKeys = [
        ForeignKey(
            entity = MemoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["memoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class MemorySideEntity(
    val memoryId: String,
    val userId: String,
    val body: String,
    val updatedAt: Long,
)

/** A memory with its photos and sides, as the screens read them. */
data class MemoryWithParts(
    @Embedded val memory: MemoryEntity,
    @Relation(parentColumn = "id", entityColumn = "memoryId")
    val photos: List<MemoryPhotoEntity>,
    @Relation(parentColumn = "id", entityColumn = "memoryId")
    val sides: List<MemorySideEntity>,
)

fun Memory.toEntity() =
    MemoryEntity(
        id = id,
        title = title,
        happenedOn = happenedOn.toString(),
        placeName = placeName,
        createdBy = createdBy,
        coverPhotoId = coverPhotoId,
        createdAt = createdAt.toEpochMicros(),
        updatedAt = updatedAt.toEpochMicros(),
        lat = position?.lat,
        lng = position?.lng,
        songId = songId,
    )

fun MemoryPhoto.toEntity() = MemoryPhotoEntity(id, memoryId, path, width, height, position)

fun MemorySide.toEntity() = MemorySideEntity(memoryId, userId, body, updatedAt.toEpochMicros())

fun MemoryWithParts.toModel() =
    Memory(
        id = memory.id,
        title = memory.title,
        happenedOn = LocalDate.parse(memory.happenedOn),
        placeName = memory.placeName,
        createdBy = memory.createdBy,
        coverPhotoId = memory.coverPhotoId,
        photos =
            photos
                .sortedBy { it.position }
                .map { MemoryPhoto(it.id, it.memoryId, it.path, it.width, it.height, it.position) },
        sides = sides.map { MemorySide(it.memoryId, it.userId, it.body, instantOfEpochMicros(it.updatedAt)) },
        createdAt = instantOfEpochMicros(memory.createdAt),
        updatedAt = instantOfEpochMicros(memory.updatedAt),
        position = memory.lat?.let { lat -> memory.lng?.let { GeoPoint(lat, it) } },
        songId = memory.songId,
    )
