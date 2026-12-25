package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.MemoryPhoto
import com.hypergrapher.flove.core.model.memories.MemorySide
import com.hypergrapher.flove.core.model.memories.OnThisDayMemory
import com.hypergrapher.flove.core.model.music.SongPick
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import javax.inject.Inject

class SupabaseMemoriesDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : MemoriesDataSource {
        private val postgrest get() = checkNotNull(supabase.client) { "Backend not configured" }.postgrest

        override suspend fun list(): List<Memory> =
            postgrest.rpc("list_memories").decodeAs<List<MemoryDto>>().map { it.toModel() }

        override suspend fun create(
            title: String,
            happenedOn: LocalDate?,
            placeName: String?,
            side: String?,
            position: GeoPoint?,
            song: SongPick?,
        ): String =
            postgrest
                .rpc(
                    "create_memory",
                    buildJsonObject {
                        put("p_title", title)
                        put("p_happened_on", happenedOn?.toString()?.let(::JsonPrimitive) ?: JsonNull)
                        put("p_place_name", placeName?.let(::JsonPrimitive) ?: JsonNull)
                        put("p_side_body", side?.let(::JsonPrimitive) ?: JsonNull)
                        put("p_lat", position?.lat?.let(::JsonPrimitive) ?: JsonNull)
                        put("p_lng", position?.lng?.let(::JsonPrimitive) ?: JsonNull)
                        put("p_song", song.json())
                    },
                ).decodeAs<String>()

        override suspend fun update(
            memoryId: String,
            title: String,
            happenedOn: LocalDate,
            placeName: String?,
            position: GeoPoint?,
            song: SongPick?,
        ) {
            postgrest.rpc(
                "update_memory",
                buildJsonObject {
                    put("p_memory", memoryId)
                    put("p_title", title)
                    put("p_happened_on", happenedOn.toString())
                    put("p_place_name", placeName?.let(::JsonPrimitive) ?: JsonNull)
                    put("p_lat", position?.lat?.let(::JsonPrimitive) ?: JsonNull)
                    put("p_lng", position?.lng?.let(::JsonPrimitive) ?: JsonNull)
                    put("p_song", song.json())
                },
            )
        }

        override suspend fun setSide(
            memoryId: String,
            body: String,
        ) {
            postgrest.rpc(
                "set_memory_side",
                buildJsonObject {
                    put("p_memory", memoryId)
                    put("p_body", body)
                },
            )
        }

        override suspend fun askForSide(memoryId: String) {
            postgrest.rpc("ask_memory_side", buildJsonObject { put("p_memory", memoryId) })
        }

        override suspend fun addPhoto(
            memoryId: String,
            path: String,
            width: Int,
            height: Int,
        ): String =
            postgrest
                .rpc(
                    "add_memory_photo",
                    buildJsonObject {
                        put("p_memory", memoryId)
                        put("p_path", path)
                        put("p_width", width)
                        put("p_height", height)
                    },
                ).decodeAs<String>()

        override suspend fun removePhoto(photoId: String): String =
            postgrest
                .rpc("remove_memory_photo", buildJsonObject { put("p_photo", photoId) })
                .decodeAs<String>()

        override suspend fun delete(memoryId: String): List<String> =
            postgrest
                .rpc("delete_memory", buildJsonObject { put("p_memory", memoryId) })
                .decodeAs<List<String>>()

        override suspend fun onThisDay(): List<OnThisDayMemory> =
            postgrest.rpc("on_this_day").decodeAs<List<OnThisDayDto>>().map { it.toModel() }
    }

/** One memory as `list_memories` returns it (the photos and sides nested). */
@Serializable
private data class MemoryDto(
    val id: String,
    val title: String,
    @SerialName("happened_on") val happenedOn: String,
    @SerialName("place_name") val placeName: String? = null,
    @SerialName("created_by") val createdBy: String,
    @SerialName("cover_photo_id") val coverPhotoId: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    val photos: List<PhotoDto> = emptyList(),
    val sides: List<SideDto> = emptyList(),
    val lat: Double? = null,
    val lng: Double? = null,
    @SerialName("song_id") val songId: String? = null,
) {
    fun toModel() =
        Memory(
            id = id,
            title = title,
            happenedOn = LocalDate.parse(happenedOn),
            placeName = placeName,
            createdBy = createdBy,
            coverPhotoId = coverPhotoId,
            photos = photos.map { it.toModel(id) },
            sides = sides.map { it.toModel(id) },
            createdAt = parseInstant(createdAt),
            updatedAt = parseInstant(updatedAt),
            position = lat?.let { la -> lng?.let { GeoPoint(la, it) } },
            songId = songId,
        )
}

@Serializable
private data class PhotoDto(
    val id: String,
    val path: String,
    val width: Int,
    val height: Int,
    val position: Int = 0,
) {
    fun toModel(memoryId: String) =
        MemoryPhoto(id = id, memoryId = memoryId, path = path, width = width, height = height, position = position)
}

@Serializable
private data class SideDto(
    @SerialName("user_id") val userId: String,
    val body: String,
    @SerialName("updated_at") val updatedAt: String,
) {
    fun toModel(memoryId: String) =
        MemorySide(memoryId = memoryId, userId = userId, body = body, updatedAt = parseInstant(updatedAt))
}

@Serializable
private data class OnThisDayDto(
    val id: String,
    val title: String,
    @SerialName("happened_on") val happenedOn: String,
    @SerialName("place_name") val placeName: String? = null,
    @SerialName("cover_path") val coverPath: String? = null,
    @SerialName("years_ago") val yearsAgo: Int,
) {
    fun toModel() =
        OnThisDayMemory(
            id = id,
            title = title,
            happenedOn = LocalDate.parse(happenedOn),
            placeName = placeName,
            coverPath = coverPath,
            yearsAgo = yearsAgo,
        )
}
