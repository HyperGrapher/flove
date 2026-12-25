package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.music.FoundSong
import com.hypergrapher.flove.core.model.music.HumSound
import com.hypergrapher.flove.core.model.music.MomentSong
import com.hypergrapher.flove.core.model.music.MomentSource
import com.hypergrapher.flove.core.model.music.ResolvedSong
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongLookup
import com.hypergrapher.flove.core.model.music.SongPick
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongSearch
import com.hypergrapher.flove.core.model.music.SongSearchState
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyVersion
import com.hypergrapher.flove.core.model.music.Track
import io.github.jan.supabase.SupabaseClient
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
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

@Suppress("TooManyFunctions") // one per server function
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

        override suspend fun resolve(text: String): ResolvedSong =
            resolvedSong(
                client.askMusic("resolve") {
                    put("text", text)
                },
            )

        override suspend fun parts(): Set<String> =
            lenientJson.decodeFromString<Map<String, Boolean>>(client.askMusic("config") {}).filterValues { it }.keys

        override suspend fun search(
            query: String,
            service: SongService,
            offset: Int,
        ): SongSearch =
            songSearch(
                client.askMusic("search") {
                    put("query", query)
                    put("service", service.key)
                    put("offset", offset)
                },
            )

        override suspend fun match(youtubeId: String): SpotifyVersion? =
            spotifyVersion(client.askMusic("match") { put("id", youtubeId) })

        override suspend fun setOurSong(songId: String?) {
            postgrest.rpc("set_our_song", buildJsonObject { text("p_song", songId) })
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

internal val lenientJson = Json { ignoreUnknownKeys = true }

/** The Edge Function `music`: everything it does is one of its actions. */
internal suspend fun SupabaseClient.askMusic(
    action: String,
    what: JsonObjectBuilder.() -> Unit,
): String =
    functions
        .invoke("music") {
            contentType(ContentType.Application.Json)
            setBody(
                buildJsonObject {
                    put("action", action)
                    what()
                }.toString(),
            )
        }.bodyAsText()

/** The answer of the function `music`, action `resolve`. */
internal fun resolvedSong(body: String): ResolvedSong {
    val answer = lenientJson.decodeFromString<ResolveDto>(body)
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

/** The answer of the function `music`, action `search`. */
internal fun songSearch(body: String): SongSearch {
    val answer = lenientJson.decodeFromString<SearchDto>(body)
    return SongSearch(
        state =
            when (answer.state) {
                "ok" -> SongSearchState.Ok
                "off" -> SongSearchState.Off
                "used_up" -> SongSearchState.UsedUp
                else -> SongSearchState.Unavailable
            },
        results = answer.results.mapNotNull { it.toModel() },
        more = answer.more,
        backAt = answer.backAt?.let(::parseInstant),
    )
}

/** The answer of the function `music`, action `match`; null when Spotify doesn't have the song. */
internal fun spotifyVersion(body: String): SpotifyVersion? =
    lenientJson
        .decodeFromString<MatchDto>(body)
        .also { check(it.state == "ok") { "no answer" } }
        .spotify
        ?.toModel()

/** `p_song` of the memories and letters: null leaves the song as it is, an empty object takes it off. */
internal fun SongPick?.json(): JsonElement =
    when (this) {
        null -> {
            JsonNull
        }

        SongPick.Remove -> {
            buildJsonObject {}
        }

        is SongPick.Ours -> {
            buildJsonObject { put("id", songId) }
        }

        is SongPick.New -> {
            buildJsonObject {
                put("service", ref.service.key)
                put("external_id", ref.id)
                title?.let { put("title", it) }
                artist?.let { put("artist", it) }
            }
        }
    }

@Serializable
private data class SearchDto(
    val state: String,
    val results: List<FoundDto> = emptyList(),
    val more: Boolean = false,
    @SerialName("back_at") val backAt: String? = null,
)

@Serializable
private data class FoundDto(
    val service: String,
    @SerialName("external_id") val externalId: String,
    val title: String,
    val artist: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("cover_w") val coverWidth: Int? = null,
    @SerialName("cover_h") val coverHeight: Int? = null,
    @SerialName("duration_ms") val durationMs: Long? = null,
) {
    fun toModel(): FoundSong? =
        SongService.of(service)?.let {
            FoundSong(SongRef(it, externalId), Track(title, artist, coverUrl, coverWidth, coverHeight, durationMs))
        }
}

@Serializable
private data class MatchDto(
    val state: String,
    val spotify: SpotifyVersionDto? = null,
)

@Serializable
internal data class SpotifyVersionDto(
    val id: String,
    val sure: Boolean = false,
    val title: String,
    val artist: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("duration_ms") val durationMs: Long? = null,
) {
    fun toModel() = SpotifyVersion(id, sure, title, artist, coverUrl, durationMs)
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
    @SerialName("letter_id") val letterId: String? = null,
    val hum: HumSound? = null,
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
                letterId = letterId,
                hum = hum,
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
    val spotify: SpotifyVersionDto? = null,
    @SerialName("matched_at") val matchedAt: String? = null,
) {
    fun toModel() =
        Track(
            title,
            artist,
            coverUrl,
            coverWidth,
            coverHeight,
            durationMs,
            parseInstant(fetchedAt),
            spotify?.toModel(),
            matchedAt?.let(::parseInstant),
        )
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
