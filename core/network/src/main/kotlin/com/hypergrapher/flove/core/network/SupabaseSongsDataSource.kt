package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.music.MomentSong
import com.hypergrapher.flove.core.model.music.MomentSource
import com.hypergrapher.flove.core.model.music.ResolvedSong
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongLookup
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.Track
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

class SupabaseSongsDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : SongsDataSource {
        private val client get() = checkNotNull(supabase.client) { "Backend not configured" }
        private val postgrest get() = client.postgrest

        override suspend fun list(
            before: Instant?,
            limit: Int,
        ): List<Song> =
            postgrest
                .rpc(
                    "song_list",
                    buildJsonObject {
                        text("p_before", before?.toString())
                        put("p_limit", limit)
                    },
                ).decodeAs<List<SongDto>>()
                .mapNotNull { it.toModel() }

        override suspend fun moments(): List<MomentSong> =
            postgrest.rpc("moment_songs").decodeAs<List<MomentDto>>().mapNotNull { it.toModel() }

        override suspend fun resolve(text: String): ResolvedSong {
            val answer =
                client.functions.invoke("music") {
                    contentType(ContentType.Application.Json)
                    setBody(
                        buildJsonObject {
                            put("action", "resolve")
                            put("text", text)
                        }.toString(),
                    )
                }
            return resolvedSong(answer.bodyAsText())
        }

        override suspend fun share(
            song: SongDraft,
            today: Boolean,
        ): String =
            postgrest
                .rpc(
                    "share_song",
                    buildJsonObject {
                        draft(song)
                        put("p_today", today)
                    },
                ).decodeAs<String>()

        override suspend fun edit(
            songId: String,
            title: String?,
            artist: String?,
            note: String?,
        ) {
            postgrest.rpc(
                "edit_song",
                buildJsonObject {
                    put("p_id", songId)
                    text("p_title", title)
                    text("p_artist", artist)
                    text("p_note", note)
                },
            )
        }

        override suspend fun delete(songId: String) {
            postgrest.rpc("delete_song", buildJsonObject { put("p_id", songId) })
        }

        override suspend fun react(
            songId: String,
            reaction: SongReaction?,
        ) {
            postgrest.rpc(
                "react_song",
                buildJsonObject {
                    put("p_id", songId)
                    text("p_reaction", reaction?.key)
                },
            )
        }

        override suspend fun setMoment(
            song: SongDraft,
            source: MomentSource,
            setAt: Instant?,
        ) {
            postgrest.rpc(
                "set_moment_song",
                buildJsonObject {
                    draft(song)
                    put("p_source", source.key)
                    text("p_set_at", setAt?.toString())
                },
            )
        }

        override suspend fun clearMoment() {
            postgrest.rpc("clear_moment_song")
        }

        override suspend fun keepMoment(userId: String) {
            postgrest.rpc("keep_moment_song", buildJsonObject { put("p_user", userId) })
        }

        override suspend fun setMusicAbility(canPlay: Boolean?) {
            postgrest.rpc("set_music_ability", buildJsonObject { put("p_can_play", canPlay) })
        }

        private fun JsonObjectBuilder.draft(song: SongDraft) {
            put("p_service", song.ref.service.key)
            put("p_external_id", song.ref.id)
            text("p_title", song.title)
            text("p_artist", song.artist)
            text("p_note", song.note)
        }

        private fun JsonObjectBuilder.text(
            name: String,
            value: String?,
        ) {
            put(name, value?.let(::JsonPrimitive) ?: JsonNull)
        }
    }

private val lenient = Json { ignoreUnknownKeys = true }

/** The answer of the function `music`, action `resolve`. */
internal fun resolvedSong(body: String): ResolvedSong {
    val answer = lenient.decodeFromString<ResolveDto>(body)
    val service = checkNotNull(SongService.of(answer.service)) { "unknown service" }
    val lookup =
        when (answer.lookup) {
            "ok" -> SongLookup.Ok
            "not_found" -> SongLookup.NotFound
            else -> SongLookup.Unavailable
        }
    val track = answer.title?.let { Track(it, answer.artist, answer.coverUrl) }
    return ResolvedSong(SongRef(service, answer.externalId), track, lookup)
}

@Serializable
private data class ResolveDto(
    val service: String,
    @SerialName("external_id") val externalId: String,
    val lookup: String,
    val title: String? = null,
    val artist: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
)

@Serializable
internal data class SongDto(
    val id: String,
    @SerialName("shared_by") val sharedBy: String,
    val service: String,
    @SerialName("external_id") val externalId: String,
    @SerialName("own_title") val ownTitle: String? = null,
    @SerialName("own_artist") val ownArtist: String? = null,
    val note: String? = null,
    val day: String? = null,
    @SerialName("created_at") val createdAt: String,
    val track: TrackDto? = null,
    val reactions: List<SongReactionDto> = emptyList(),
) {
    /** Null for a service this version doesn't know yet. */
    fun toModel(): Song? =
        SongService.of(service)?.let {
            Song(
                id = id,
                sharedBy = sharedBy,
                ref = SongRef(it, externalId),
                ownTitle = ownTitle,
                ownArtist = ownArtist,
                note = note,
                day = day?.let(LocalDate::parse),
                createdAt = parseInstant(createdAt),
                track = track?.toModel(),
                reactions =
                    reactions
                        .mapNotNull { row -> SongReaction.of(row.reaction)?.let { kind -> row.userId to kind } }
                        .toMap(),
            )
        }
}

@Serializable
internal data class SongReactionDto(
    @SerialName("user_id") val userId: String,
    val reaction: String,
)

@Serializable
internal data class TrackDto(
    val title: String,
    val artist: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("cover_w") val coverWidth: Int? = null,
    @SerialName("cover_h") val coverHeight: Int? = null,
    @SerialName("duration_ms") val durationMs: Long? = null,
    @SerialName("fetched_at") val fetchedAt: String,
) {
    fun toModel() = Track(title, artist, coverUrl, coverWidth, coverHeight, durationMs, parseInstant(fetchedAt))
}

@Serializable
internal data class MomentDto(
    @SerialName("user_id") val userId: String,
    val service: String,
    @SerialName("external_id") val externalId: String,
    @SerialName("own_title") val ownTitle: String? = null,
    @SerialName("own_artist") val ownArtist: String? = null,
    val note: String? = null,
    val source: String,
    @SerialName("set_at") val setAt: String,
    val track: TrackDto? = null,
    val kept: Boolean = false,
) {
    fun toModel(): MomentSong? =
        SongService.of(service)?.let {
            MomentSong(
                userId = userId,
                ref = SongRef(it, externalId),
                ownTitle = ownTitle,
                ownArtist = ownArtist,
                note = note,
                source = MomentSource.of(source),
                setAt = parseInstant(setAt),
                track = track?.toModel(),
                kept = kept,
            )
        }
}
