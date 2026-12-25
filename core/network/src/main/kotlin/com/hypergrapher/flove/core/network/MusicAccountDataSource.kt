package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.music.CommonSong
import com.hypergrapher.flove.core.model.music.CommonSongs
import com.hypergrapher.flove.core.model.music.CommonSpan
import com.hypergrapher.flove.core.model.music.FoundSong
import com.hypergrapher.flove.core.model.music.Listening
import com.hypergrapher.flove.core.model.music.MusicAccount
import com.hypergrapher.flove.core.model.music.OurPlaylist
import com.hypergrapher.flove.core.model.music.RecentSong
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.Track
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import javax.inject.Inject

/** How Spotify answered in somebody's name. */
enum class AccountState(
    val key: String,
) {
    Ok("ok"),

    /** The part is switched off, by me, my partner or the server. */
    Off("off"),
    Again("again"),
    NotListed("not_listed"),

    /** The playlist was deleted in Spotify. */
    Gone("gone"),
    Unavailable("unavailable"),
    ;

    companion object {
        fun of(key: String): AccountState = entries.firstOrNull { it.key == key } ?: Unavailable
    }
}

/** [value] is there when [state] is Ok, and null when there is nothing, like no song playing. */
data class AccountAnswer<out T>(
    val state: AccountState,
    val value: T? = null,
)

/** The connected Spotify account (docs/design/14-music.md 7). The phone never sees a token of Spotify. */
interface MusicAccountDataSource {
    /** `my_music_account`: my switches. */
    suspend fun account(): MusicAccount

    /** `set_music_sharing`: null leaves a switch as it is. */
    suspend fun setSharing(
        now: Boolean? = null,
        taste: Boolean? = null,
        recent: Boolean? = null,
    ): MusicAccount

    /** `disconnect_music`: forgets the token and every switch. */
    suspend fun disconnect()

    /** The function trades the browser's [code] for a token; [verifier] proves that this phone asked. */
    suspend fun connect(
        code: String,
        verifier: String,
        redirect: String,
    ): AccountState

    /** What my partner listens to, or with [mine] what I do on any device. */
    suspend fun now(mine: Boolean): AccountAnswer<Listening>

    /** My last 50 plays, each song once. */
    suspend fun recent(): AccountAnswer<List<RecentSong>>

    suspend fun common(): AccountAnswer<CommonSongs>

    /** Creates the playlist and fills it; [german] names it. */
    suspend fun createPlaylist(german: Boolean): AccountState
}

class SupabaseMusicAccountDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : MusicAccountDataSource {
        private val client get() = checkNotNull(supabase.client) { "Backend not configured" }
        private val postgrest get() = client.postgrest

        override suspend fun account(): MusicAccount =
            postgrest.rpc("my_music_account").decodeAs<MusicAccountDto>().toModel()

        override suspend fun setSharing(
            now: Boolean?,
            taste: Boolean?,
            recent: Boolean?,
        ): MusicAccount =
            postgrest
                .rpc(
                    "set_music_sharing",
                    buildJsonObject {
                        put("p_now", now?.let(::JsonPrimitive) ?: JsonNull)
                        put("p_taste", taste?.let(::JsonPrimitive) ?: JsonNull)
                        put("p_recent", recent?.let(::JsonPrimitive) ?: JsonNull)
                    },
                ).decodeAs<MusicAccountDto>()
                .toModel()

        override suspend fun disconnect() {
            postgrest.rpc("disconnect_music")
        }

        override suspend fun connect(
            code: String,
            verifier: String,
            redirect: String,
        ): AccountState =
            accountState(
                client.askMusic("connect") {
                    put("code", code)
                    put("verifier", verifier)
                    put("redirect", redirect)
                },
            )

        override suspend fun now(mine: Boolean): AccountAnswer<Listening> {
            val body = client.askMusic("now") { if (mine) put("mine", true) }
            return listening(body, Instant.now())
        }

        override suspend fun recent(): AccountAnswer<List<RecentSong>> = recentSongs(client.askMusic("recent") {})

        override suspend fun common(): AccountAnswer<CommonSongs> = commonSongs(client.askMusic("common") {})

        override suspend fun createPlaylist(german: Boolean): AccountState =
            accountState(client.askMusic("playlist_create") { put("language", if (german) "de" else "en") })
    }

internal fun accountState(body: String): AccountState =
    AccountState.of(lenientJson.decodeFromString<StateDto>(body).state)

/** The age of the answer is counted back from this phone's own [received], so a wrong clock doesn't move the bar. */
internal fun listening(
    body: String,
    received: Instant,
): AccountAnswer<Listening> {
    val dto = lenientJson.decodeFromString<ListeningDto>(body)
    val song = dto.song?.toModel()
    val value = song?.let { Listening(it, dto.playing, dto.positionMs, received.minusMillis(dto.ageMs)) }
    return AccountAnswer(AccountState.of(dto.state), value)
}

internal fun recentSongs(body: String): AccountAnswer<List<RecentSong>> {
    val dto = lenientJson.decodeFromString<RecentDto>(body)
    val songs =
        dto.songs.mapNotNull { row ->
            row.toModel()?.let { song -> RecentSong(song, row.times.map(::parseInstant).sortedDescending()) }
        }
    return AccountAnswer(AccountState.of(dto.state), songs)
}

internal fun commonSongs(body: String): AccountAnswer<CommonSongs> {
    val dto = lenientJson.decodeFromString<CommonDto>(body)
    val both = dto.both.mapNotNull { row -> row.toModel()?.let { CommonSong(it, CommonSpan.of(row.span.orEmpty())) } }
    return AccountAnswer(AccountState.of(dto.state), CommonSongs(both, dto.tips.mapNotNull { it.toModel() }))
}

@Serializable
private data class StateDto(
    val state: String,
)

@Serializable
private data class ListeningDto(
    val state: String,
    val song: AccountSongDto? = null,
    val playing: Boolean = false,
    @SerialName("position_ms") val positionMs: Long = 0,
    @SerialName("age_ms") val ageMs: Long = 0,
)

@Serializable
private data class RecentDto(
    val state: String,
    val songs: List<AccountSongDto> = emptyList(),
)

@Serializable
private data class CommonDto(
    val state: String,
    val both: List<AccountSongDto> = emptyList(),
    val tips: List<AccountSongDto> = emptyList(),
)

@Serializable
private data class AccountSongDto(
    val service: String,
    @SerialName("external_id") val externalId: String,
    val title: String,
    val artist: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("cover_w") val coverWidth: Int? = null,
    @SerialName("cover_h") val coverHeight: Int? = null,
    @SerialName("duration_ms") val durationMs: Long? = null,
    val times: List<String> = emptyList(),
    val span: String? = null,
) {
    fun toModel(): FoundSong? =
        SongService.of(service)?.let {
            FoundSong(SongRef(it, externalId), Track(title, artist, coverUrl, coverWidth, coverHeight, durationMs))
        }
}

@Serializable
internal data class MusicAccountDto(
    val connected: Boolean,
    val works: Boolean,
    val again: Boolean,
    val scopes: Set<String> = emptySet(),
    @SerialName("show_now") val showNow: Boolean = false,
    @SerialName("show_recent") val showRecent: Boolean = false,
    @SerialName("share_taste") val shareTaste: Boolean = false,
    val playlist: PlaylistDto? = null,
    @SerialName("partner_shows_now") val partnerShowsNow: Boolean = false,
    @SerialName("partner_shares_taste") val partnerSharesTaste: Boolean = false,
) {
    fun toModel() =
        MusicAccount(
            connected = connected,
            works = works,
            again = again,
            scopes = scopes,
            showNow = showNow,
            showRecent = showRecent,
            shareTaste = shareTaste,
            playlist = playlist?.let { OurPlaylist(it.id, it.songs, it.leftOut, it.waits) },
            partnerShowsNow = partnerShowsNow,
            partnerSharesTaste = partnerSharesTaste,
        )
}

@Serializable
internal data class PlaylistDto(
    val id: String,
    val songs: Int,
    @SerialName("left_out") val leftOut: Int = 0,
    val waits: Boolean = false,
)
