package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.music.ListenSession
import com.hypergrapher.flove.core.model.music.ListenSong
import com.hypergrapher.flove.core.model.music.ListenState
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.SongCard
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.broadcast
import io.github.jan.supabase.realtime.broadcastFlow
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import java.time.Instant
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

/** What a phone wants of a session that runs (`set_listen_state`). */
enum class ListenAction(
    val key: String,
) {
    Play("play"),
    Pause("pause"),
    Seek("seek"),
    Next("next"),

    /** This phone has the first song loaded. */
    Ready("ready"),

    /** "Start without waiting". */
    Start("start"),
}

/** "Listen together" (docs/design/14-music.md 8). Every call answers with the session as it is afterwards. */
@Suppress("TooManyFunctions") // one per function of the server
interface ListenDataSource {
    suspend fun serverTime(): Instant

    /** `my_listen_session`; with [here] my page is open, which keeps me in. */
    suspend fun session(here: Boolean): ListenSession?

    /** `invite_listen`: an invitation, my yes to one that waits, or the song that plays next at once. */
    suspend fun invite(
        song: PlayableSong,
        positionMs: Long,
    ): ListenSession

    suspend fun join(): ListenSession

    /** [seq]: the state I saw, for `next` and `ready`. */
    suspend fun set(
        action: ListenAction,
        positionMs: Long? = null,
        seq: Int? = null,
    ): ListenSession

    suspend fun queue(song: PlayableSong): ListenSession

    /** `fill_listen`: ten of Our songs. */
    suspend fun fill(): ListenSession

    suspend fun drop(id: String): ListenSession

    /** I go, or I say "Not now". */
    suspend fun leave(): ListenSession?

    /** `keep_listened`: how many songs are new in Our songs. */
    suspend fun keep(): Int
}

/** What travels between the two phones. Nothing of it is stored. */
enum class ListenSignal(
    val key: String,
) {
    /** The channel is open, also after a lost connection: something may have been missed. */
    Open("open"),

    /** "Read again". */
    Again("again"),
    Heart("heart"),
}

interface ListenRoomDataSource {
    /** The couple's private channel while it is collected; [outgoing] is sent. Fails when it can't be opened. */
    fun room(
        coupleId: String,
        outgoing: Flow<ListenSignal>,
    ): Flow<ListenSignal>
}

class SupabaseListenDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : ListenDataSource {
        private val postgrest get() = checkNotNull(supabase.client) { "Backend not configured" }.postgrest

        private suspend fun ask(
            function: String,
            words: JsonObjectBuilder.() -> Unit = {},
        ): String = postgrest.rpc(function, buildJsonObject(words)).data

        override suspend fun serverTime(): Instant =
            parseInstant(lenientJson.decodeFromString<String>(ask("server_time")))

        override suspend fun session(here: Boolean): ListenSession? =
            listenSession(ask("my_listen_session") { put("p_here", here) })

        override suspend fun invite(
            song: PlayableSong,
            positionMs: Long,
        ): ListenSession =
            listening("invite_listen") {
                name(song)
                put("p_position_ms", positionMs)
            }

        override suspend fun join(): ListenSession = listening("join_listen")

        override suspend fun set(
            action: ListenAction,
            positionMs: Long?,
            seq: Int?,
        ): ListenSession =
            listening("set_listen_state") {
                put("p_action", action.key)
                positionMs?.let { put("p_position_ms", it) }
                seq?.let { put("p_seq", it) }
            }

        override suspend fun queue(song: PlayableSong): ListenSession = listening("queue_listen") { name(song) }

        override suspend fun fill(): ListenSession = listening("fill_listen")

        override suspend fun drop(id: String): ListenSession = listening("drop_listen") { put("p_id", id) }

        override suspend fun leave(): ListenSession? = listenSession(ask("leave_listen"))

        override suspend fun keep(): Int = ask("keep_listened").trim().toInt()

        private suspend fun listening(
            function: String,
            words: JsonObjectBuilder.() -> Unit = {},
        ): ListenSession = checkNotNull(listenSession(ask(function, words))) { "No session" }

        /** A song that the server never looked up brings its name along. */
        private fun JsonObjectBuilder.name(song: PlayableSong) {
            put("p_service", song.ref.service.key)
            put("p_external_id", song.ref.id)
            song.title?.let { put("p_title", it.take(NAME)) }
            song.artist?.let { put("p_artist", it.take(NAME)) }
        }

        private companion object {
            const val NAME = 80
        }
    }

/** "Read again" and hearts over the couple's private channel (RLS on `realtime.messages`). */
class SupabaseListenRoomDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : ListenRoomDataSource {
        override fun room(
            coupleId: String,
            outgoing: Flow<ListenSignal>,
        ): Flow<ListenSignal> {
            val client = supabase.client ?: return emptyFlow()
            return callbackFlow {
                val channel = client.channel("listen:$coupleId") { isPrivate = true }
                val hearing =
                    listOf(ListenSignal.Again, ListenSignal.Heart).map { signal ->
                        launch { channel.broadcastFlow<JsonObject>(signal.key).collect { trySend(signal) } }
                    }
                try {
                    withTimeout(JOIN_TIMEOUT) { channel.subscribe(blockUntilSubscribed = true) }
                } catch (e: TimeoutCancellationException) {
                    // a failed attempt, not a cancellation: the caller tries again
                    throw java.io.IOException("Listening room join timed out", e)
                }
                val opening =
                    launch {
                        channel.status
                            .filter { it == RealtimeChannel.Status.SUBSCRIBED }
                            .collect { trySend(ListenSignal.Open) }
                    }
                val sending = launch { outgoing.collect { channel.broadcast(it.key, JsonObject(emptyMap())) } }
                try {
                    awaitClose()
                } finally {
                    (hearing + opening + sending).forEach { it.cancel() }
                    withContext(NonCancellable) { runCatching { client.realtime.removeChannel(channel) } }
                }
            }
        }

        private companion object {
            val JOIN_TIMEOUT = 10.seconds
        }
    }

/** The answer of every function; `null` before the first invitation. */
internal fun listenSession(body: String): ListenSession? =
    lenientJson.decodeFromString<ListenSessionDto?>(body)?.toModel()

@Serializable
private data class ListenSessionDto(
    val id: String,
    val state: String,
    @SerialName("started_by") val startedBy: String,
    @SerialName("created_at") val createdAt: String,
    val song: JsonObject,
    val queue: List<JsonObject> = emptyList(),
    @SerialName("position_ms") val positionMs: Long,
    val playing: Boolean,
    @SerialName("changed_at") val changedAt: String,
    @SerialName("changed_by") val changedBy: String? = null,
    val seq: Int,
    val here: Set<String> = emptySet(),
    @SerialName("can_play") val canPlay: Set<String> = emptySet(),
    val played: Int = 0,
    @SerialName("began_at") val beganAt: String? = null,
    @SerialName("ended_at") val endedAt: String? = null,
    @SerialName("ended_by") val endedBy: String? = null,
) {
    fun toModel() =
        ListenSession(
            id = id,
            state =
                when (state) {
                    "invited" -> ListenState.Invited
                    "waiting" -> ListenState.Waiting
                    "on" -> ListenState.On
                    else -> ListenState.Over
                },
            startedBy = startedBy,
            createdAt = parseInstant(createdAt),
            song = song.toSong(),
            queue = queue.map { it.toSong() },
            positionMs = positionMs,
            playing = playing,
            changedAt = parseInstant(changedAt),
            changedBy = changedBy,
            seq = seq,
            here = here,
            canPlay = canPlay,
            played = played,
            beganAt = beganAt?.let(::parseInstant),
            endedAt = endedAt?.let(::parseInstant),
            endedBy = endedBy,
        )
}

@Serializable
private data class ListenRowDto(
    val id: String,
    @SerialName("added_by") val addedBy: String,
    @SerialName("duration_ms") val durationMs: Long? = null,
)

/** A song of the games with three words more. */
private fun JsonObject.toSong(): ListenSong {
    val row = lenientJson.decodeFromJsonElement<ListenRowDto>(this)
    return ListenSong(row.id, row.addedBy, lenientJson.decodeFromJsonElement<SongCard>(this), row.durationMs)
}
