package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.letters.Letter
import com.hypergrapher.flove.core.model.letters.LetterBody
import com.hypergrapher.flove.core.model.letters.LetterOccasion
import com.hypergrapher.flove.core.model.letters.LetterStatus
import com.hypergrapher.flove.core.model.letters.LetterTrigger
import com.hypergrapher.flove.core.model.music.SongPick
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import javax.inject.Inject

class SupabaseLettersDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : LettersDataSource {
        private val postgrest get() = checkNotNull(supabase.client) { "Backend not configured" }.postgrest

        override suspend fun list(): List<Letter> =
            postgrest.rpc("letter_list").decodeAs<List<LetterDto>>().map { it.toModel() }

        override suspend fun createDraft(
            occasion: String,
            title: String,
            body: String,
            openAt: Instant?,
            song: SongPick?,
        ): String =
            postgrest
                .rpc(
                    "create_letter_draft",
                    buildJsonObject {
                        put("p_occasion", occasion)
                        put("p_title", title)
                        put("p_body", body)
                        put("p_open_at", openAt?.toString()?.let(::JsonPrimitive) ?: JsonNull)
                        put("p_song", song.json())
                    },
                ).decodeAs<String>()

        override suspend fun updateDraft(
            letterId: String,
            title: String,
            body: String,
            openAt: Instant?,
            photoPath: String?,
            clearPhoto: Boolean,
            song: SongPick?,
        ) {
            postgrest.rpc(
                "update_letter_draft",
                buildJsonObject {
                    put("p_letter", letterId)
                    put("p_title", title)
                    put("p_body", body)
                    put("p_open_at", openAt?.toString()?.let(::JsonPrimitive) ?: JsonNull)
                    put("p_photo_path", photoPath?.let(::JsonPrimitive) ?: JsonNull)
                    put("p_clear_photo", clearPhoto)
                    put("p_song", song.json())
                },
            )
        }

        override suspend fun deleteDraft(letterId: String): String? =
            postgrest
                .rpc("delete_letter_draft", buildJsonObject { put("p_letter", letterId) })
                .decodeAs<String?>()

        override suspend fun seal(letterId: String) {
            postgrest.rpc("seal_letter", buildJsonObject { put("p_letter", letterId) })
        }

        override suspend fun open(letterId: String) {
            postgrest.rpc("open_letter", buildJsonObject { put("p_letter", letterId) })
        }

        override suspend fun body(letterId: String): LetterBody? =
            postgrest
                .from("letter_bodies")
                .select {
                    filter { eq("letter_id", letterId) }
                }.decodeSingleOrNull<LetterBodyDto>()
                ?.toModel()

        override suspend fun thread(letterId: String): List<ThreadMessage> =
            postgrest
                .from("thread_messages")
                .select {
                    filter {
                        eq("subject_type", "letter")
                        eq("subject_id", letterId)
                    }
                    order("created_at", Order.ASCENDING)
                }.decodeList<ThreadMessageDto>()
                .map { it.toModel() }

        override suspend fun postMessage(
            letterId: String,
            authorId: String,
            body: String,
        ): ThreadMessage {
            val args =
                buildJsonObject {
                    put("subject_type", "letter")
                    put("subject_id", letterId)
                    put("body", body)
                }
            val posted = postgrest.rpc("post_thread_message", args).decodeAs<PostedMessageDto>()
            return ThreadMessage(posted.id, letterId, authorId, body, parseInstant(posted.createdAt))
        }

        override suspend fun markRead(letterId: String) {
            val args =
                buildJsonObject {
                    put("subject_type", "letter")
                    put("subject_id", letterId)
                }
            postgrest.rpc("mark_read", args)
        }
    }

/** One letter as `letter_list` returns it (no text: the body is read on its own). */
@Serializable
private data class LetterDto(
    val id: String,
    @SerialName("from_user") val fromUser: String,
    @SerialName("to_user") val toUser: String,
    val title: String,
    val occasion: String,
    @SerialName("trigger_kind") val triggerKind: String,
    @SerialName("open_at") val openAt: String? = null,
    @SerialName("trigger_moods") val triggerMoods: List<String> = emptyList(),
    val status: String,
    @SerialName("sealed_at") val sealedAt: String? = null,
    @SerialName("delivered_at") val deliveredAt: String? = null,
    @SerialName("opened_at") val openedAt: String? = null,
    @SerialName("created_at") val createdAt: String,
) {
    fun toModel() =
        Letter(
            id = id,
            fromUser = fromUser,
            toUser = toUser,
            title = title,
            occasion = LetterOccasion.fromKey(occasion) ?: LetterOccasion.Anytime,
            trigger = LetterTrigger.fromKey(triggerKind),
            openAt = openAt?.let(::parseInstant),
            triggerMoods = triggerMoods,
            status = LetterStatus.fromKey(status),
            sealedAt = sealedAt?.let(::parseInstant),
            deliveredAt = deliveredAt?.let(::parseInstant),
            openedAt = openedAt?.let(::parseInstant),
            createdAt = parseInstant(createdAt),
        )
}

/** A letter's text and photo, from `letter_bodies` (RLS decides whether the caller may read them). */
@Serializable
private data class LetterBodyDto(
    @SerialName("letter_id") val letterId: String,
    val body: String,
    @SerialName("photo_path") val photoPath: String? = null,
    @SerialName("song_id") val songId: String? = null,
) {
    fun toModel() = LetterBody(letterId = letterId, body = body, photoPath = photoPath, songId = songId)
}
