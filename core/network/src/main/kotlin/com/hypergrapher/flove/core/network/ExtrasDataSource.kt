package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.games.CheckIn
import com.hypergrapher.flove.core.model.games.CheckInValue
import com.hypergrapher.flove.core.model.games.CupState
import com.hypergrapher.flove.core.model.games.DateIdeas
import com.hypergrapher.flove.core.model.games.ExtrasState
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import javax.inject.Inject

/** Explore's extras (M16, docs/design/02-backend.md 4.10). Every rule is on the server; the app only asks. */
@Suppress("TooManyFunctions") // one per server function
interface ExtrasDataSource {
    suspend fun state(): ExtrasState

    /** This week's check-in; the first of us to ask makes it. */
    suspend fun startCheckIn(): CheckIn

    suspend fun checkIn(id: String): CheckIn

    /** Saves [answers] (null takes one back); [done] also finishes my part. */
    suspend fun answerCheckIn(
        id: String,
        answers: Map<String, CheckInValue?>,
        done: Boolean,
    ): CheckIn

    suspend fun markCheckInRevealed(id: String)

    suspend fun reactCheckIn(
        cardId: String,
        reaction: String?,
    )

    /** One more week, asked for in the check-in [checkInId]. */
    suspend fun extendExperiment(
        id: String,
        checkInId: String,
    )

    suspend fun dateIdeas(tag: String?): DateIdeas

    /** True when my yes made a match. */
    suspend fun voteDateIdea(
        id: String,
        vote: String,
    ): Boolean

    suspend fun saveCup(scores: Map<String, Int>): CupState

    suspend fun addBucketItem(
        title: String,
        source: String,
        sourceKey: String?,
    )

    suspend fun setBucketItemDone(
        id: String,
        done: Boolean,
    )

    suspend fun deleteBucketItem(id: String)

    /** The thread under an open check-in card, oldest first. */
    suspend fun thread(cardId: String): List<ThreadMessage>

    suspend fun postMessage(
        cardId: String,
        authorId: String,
        body: String,
    ): ThreadMessage

    suspend fun markThreadRead(cardId: String)
}

private val extrasJson = Json { ignoreUnknownKeys = true }

@Suppress("TooManyFunctions") // one per server function
class SupabaseExtrasDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : ExtrasDataSource {
        private val postgrest get() = checkNotNull(supabase.client) { "Backend not configured" }.postgrest

        private suspend fun <T> read(
            function: String,
            serializer: KSerializer<T>,
            args: JsonObjectBuilder.() -> Unit = {},
        ): T = extrasJson.decodeFromString(serializer, postgrest.rpc(function, buildJsonObject(args)).data)

        private suspend fun call(
            function: String,
            args: JsonObjectBuilder.() -> Unit,
        ) {
            postgrest.rpc(function, buildJsonObject(args))
        }

        override suspend fun state(): ExtrasState = read("extras_state", ExtrasState.serializer())

        override suspend fun startCheckIn(): CheckIn = read("start_or_get_checkin", CheckIn.serializer())

        override suspend fun checkIn(id: String): CheckIn = read("get_checkin", CheckIn.serializer()) { put("id", id) }

        override suspend fun answerCheckIn(
            id: String,
            answers: Map<String, CheckInValue?>,
            done: Boolean,
        ): CheckIn =
            read("answer_checkin", CheckIn.serializer()) {
                put("id", id)
                putJsonObject("answers") {
                    answers.forEach { (key, value) ->
                        put(
                            key,
                            value?.let { extrasJson.encodeToJsonElement(CheckInValue.serializer(), it) } ?: JsonNull,
                        )
                    }
                }
                put("done", done)
            }

        override suspend fun markCheckInRevealed(id: String) = call("mark_checkin_revealed") { put("id", id) }

        override suspend fun reactCheckIn(
            cardId: String,
            reaction: String?,
        ) = call("react_checkin") {
            put("card_id", cardId)
            put("reaction", reaction.orNull())
        }

        override suspend fun extendExperiment(
            id: String,
            checkInId: String,
        ) = call("extend_experiment") {
            put("id", id)
            put("checkin_id", checkInId)
        }

        override suspend fun dateIdeas(tag: String?): DateIdeas =
            read("next_date_ideas", DateIdeas.serializer()) {
                put("filter", tag.orNull())
                put("max_count", MAX_IDEAS)
            }

        override suspend fun voteDateIdea(
            id: String,
            vote: String,
        ): Boolean =
            postgrest
                .rpc(
                    "vote_date_idea",
                    buildJsonObject {
                        put("id", id)
                        put("vote", vote)
                    },
                ).decodeAs<Boolean>()

        override suspend fun saveCup(scores: Map<String, Int>): CupState =
            read("save_cup_result", CupState.serializer()) {
                putJsonObject("scores") { scores.forEach { (way, n) -> put(way, n) } }
            }

        override suspend fun addBucketItem(
            title: String,
            source: String,
            sourceKey: String?,
        ) = call("add_bucket_item") {
            put("title", title)
            put("source", source)
            put("source_key", sourceKey.orNull())
        }

        override suspend fun setBucketItemDone(
            id: String,
            done: Boolean,
        ) = call("toggle_bucket_item") {
            put("id", id)
            put("done", done)
        }

        override suspend fun deleteBucketItem(id: String) = call("delete_bucket_item") { put("id", id) }

        override suspend fun thread(cardId: String): List<ThreadMessage> =
            postgrest
                .from("thread_messages")
                .select {
                    filter {
                        eq("subject_type", SUBJECT)
                        eq("subject_id", cardId)
                    }
                    order("created_at", Order.ASCENDING)
                }.decodeList<ThreadMessageDto>()
                .map { it.toModel() }

        override suspend fun postMessage(
            cardId: String,
            authorId: String,
            body: String,
        ): ThreadMessage {
            val posted =
                postgrest
                    .rpc(
                        "post_thread_message",
                        buildJsonObject {
                            put("subject_type", SUBJECT)
                            put("subject_id", cardId)
                            put("body", body)
                        },
                    ).decodeAs<PostedMessageDto>()
            return ThreadMessage(posted.id, cardId, authorId, body, parseInstant(posted.createdAt))
        }

        override suspend fun markThreadRead(cardId: String) =
            call("mark_read") {
                put("subject_type", SUBJECT)
                put("subject_id", cardId)
            }

        private fun String?.orNull() = this?.let(::JsonPrimitive) ?: JsonNull

        private companion object {
            const val SUBJECT = "checkin"
            const val MAX_IDEAS = 60
        }
    }
