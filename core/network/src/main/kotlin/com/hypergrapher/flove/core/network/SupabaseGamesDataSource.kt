package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.games.DeckPrompts
import com.hypergrapher.flove.core.model.games.ExploreState
import com.hypergrapher.flove.core.model.games.GameHistory
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.GrowthWish
import com.hypergrapher.flove.core.model.games.LearnedSummary
import com.hypergrapher.flove.core.model.games.RoundBody
import com.hypergrapher.flove.core.model.games.RoundCard
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.broadcast
import io.github.jan.supabase.realtime.broadcastFlow
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.presenceDataFlow
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.realtime.track
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

private val gamesJson = Json { ignoreUnknownKeys = true }

/** Explore and games over the functions of docs/design/02-backend.md 4.10. */
@Suppress("TooManyFunctions") // one per server function
class SupabaseGamesDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : GamesDataSource {
        private val postgrest get() = checkNotNull(supabase.client) { "Backend not configured" }.postgrest

        private suspend fun <T> read(
            function: String,
            serializer: KSerializer<T>,
            args: JsonObjectBuilder.() -> Unit = {},
        ): T = gamesJson.decodeFromString(serializer, postgrest.rpc(function, buildJsonObject(args)).data)

        private suspend fun call(
            function: String,
            args: JsonObjectBuilder.() -> Unit,
        ) {
            postgrest.rpc(function, buildJsonObject(args))
        }

        override suspend fun exploreState(): ExploreState = read("explore_state", ExploreState.serializer())

        override suspend fun deckPrompts(deckKey: String): DeckPrompts =
            read("deck_prompts", DeckPrompts.serializer()) { put("deck_key", deckKey) }

        override suspend fun setComfort(level: Int): Int =
            postgrest.rpc("set_game_comfort", buildJsonObject { put("level", level) }).decodeAs<Int>()

        override suspend fun startRound(
            deckKey: String,
            live: Boolean,
        ): String =
            postgrest
                .rpc(
                    "start_round",
                    buildJsonObject {
                        put("deck_key", deckKey)
                        put("mode", if (live) RoundCard.MODE_LIVE else RoundCard.MODE_ASYNC)
                    },
                ).decodeAs<String>()

        override suspend fun round(roundId: String): GameRound {
            val data = read("get_round", JsonObject.serializer()) { put("round_id", roundId) }
            return GameRound(
                card = gamesJson.decodeFromJsonElement(RoundCard.serializer(), data),
                body = gamesJson.decodeFromJsonElement(RoundBody.serializer(), data),
            )
        }

        override suspend fun answer(
            promptId: String,
            role: String,
            value: GameValue,
        ) = call("answer") {
            put("round_prompt_id", promptId)
            put("role", role)
            put("value", gamesJson.encodeToJsonElement(GameValue.serializer(), value))
        }

        override suspend fun pass(
            promptId: String,
            role: String?,
        ) = call("pass_prompt") {
            put("round_prompt_id", promptId)
            putOrNull("role", role)
        }

        override suspend fun setGrowth(
            roundId: String,
            growth: GrowthWish,
        ) = call("set_growth") {
            put("round_id", roundId)
            put("focus_area", growth.focusArea)
            put("wish", growth.wish)
        }

        override suspend fun startExperiment(
            roundId: String,
            fromUserId: String,
        ) = call("start_experiment") {
            put("round_id", roundId)
            put("from_user_id", fromUserId)
        }

        override suspend fun setExperimentStatus(
            experimentId: String,
            status: String,
        ) = call("set_experiment_status") {
            put("id", experimentId)
            put("status", status)
        }

        override suspend fun setPauseWord(word: String) = call("set_pause_word") { put("text", word) }

        override suspend fun learnedSummary(): LearnedSummary = read("learned_summary", LearnedSummary.serializer())

        override suspend fun finishTurn(roundId: String) = call("finish_turn") { put("round_id", roundId) }

        override suspend fun markRevealed(roundId: String) = call("mark_revealed") { put("round_id", roundId) }

        override suspend fun react(
            promptId: String,
            reaction: String?,
        ) = call("react") {
            put("round_prompt_id", promptId)
            putOrNull("reaction", reaction)
        }

        override suspend fun nudge(roundId: String) = call("nudge_round") { put("round_id", roundId) }

        override suspend fun endRound(roundId: String) = call("end_round") { put("round_id", roundId) }

        override suspend fun deleteAnswer(
            promptId: String,
            role: String,
        ) = call("delete_my_answer") {
            put("round_prompt_id", promptId)
            put("role", role)
        }

        override suspend fun setAnswerPrivate(
            promptId: String,
            role: String,
            private: Boolean,
        ) = call("set_answer_private") {
            put("round_prompt_id", promptId)
            put("role", role)
            put("is_private", private)
        }

        override suspend fun history(
            before: Instant?,
            typeKey: String?,
        ): GameHistory =
            read("game_history", GameHistory.serializer()) {
                putOrNull("before", before?.toString())
                putOrNull("type_key", typeKey)
            }

        override suspend fun thread(promptId: String): List<ThreadMessage> =
            postgrest
                .from("thread_messages")
                .select {
                    filter {
                        eq("subject_type", SUBJECT)
                        eq("subject_id", promptId)
                    }
                    order("created_at", Order.ASCENDING)
                }.decodeList<ThreadMessageDto>()
                .map { it.toModel() }

        override suspend fun postMessage(
            promptId: String,
            authorId: String,
            body: String,
        ): ThreadMessage {
            val posted =
                postgrest
                    .rpc(
                        "post_thread_message",
                        buildJsonObject {
                            put("subject_type", SUBJECT)
                            put("subject_id", promptId)
                            put("body", body)
                        },
                    ).decodeAs<PostedMessageDto>()
            return ThreadMessage(posted.id, promptId, authorId, body, parseInstant(posted.createdAt))
        }

        override suspend fun markThreadRead(promptId: String) =
            call("mark_read") {
                put("subject_type", SUBJECT)
                put("subject_id", promptId)
            }

        private fun JsonObjectBuilder.putOrNull(
            key: String,
            value: String?,
        ) {
            put(key, value?.let(::JsonPrimitive) ?: JsonNull)
        }

        private companion object {
            const val SUBJECT = "game"
        }
    }

/** Presence and the "flip" broadcast over the couple's private channel (RLS on `realtime.messages`). */
@Singleton
class SupabaseGamesRoomDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : GamesRoomDataSource {
        override fun room(
            coupleId: String,
            place: Flow<GamePlace>,
            flips: Flow<CardFlip>,
        ): Flow<GamesRoomEvent> {
            val client = supabase.client ?: return emptyFlow()
            return callbackFlow {
                val channel = client.channel("games:$coupleId") { isPrivate = true }
                val present =
                    launch {
                        channel.presenceDataFlow<GamePlace>().collect { trySend(GamesRoomEvent.Present(it)) }
                    }
                val turned =
                    launch { channel.broadcastFlow<CardFlip>(FLIP).collect { trySend(GamesRoomEvent.Flip(it)) } }
                try {
                    withTimeout(JOIN_TIMEOUT) { channel.subscribe(blockUntilSubscribed = true) }
                } catch (e: TimeoutCancellationException) {
                    // a failed attempt, not a cancellation: the caller tries again
                    throw java.io.IOException("Games room join timed out", e)
                }
                // Presence is lost with a connection, so my place is shown again after every (silent) rejoin.
                val showing =
                    launch {
                        combine(channel.status, place) { status, here ->
                            here.takeIf { status == RealtimeChannel.Status.SUBSCRIBED }
                        }.filterNotNull().collect { channel.track(it) }
                    }
                val sending = launch { flips.collect { channel.broadcast(FLIP, it) } }
                try {
                    awaitClose()
                } finally {
                    listOf(present, turned, showing, sending).forEach { it.cancel() }
                    withContext(NonCancellable) { runCatching { client.realtime.removeChannel(channel) } }
                }
            }
        }

        private companion object {
            const val FLIP = "flip"
            val JOIN_TIMEOUT = 10.seconds
        }
    }
