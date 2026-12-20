package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.rituals.Feeling
import com.hypergrapher.flove.core.model.rituals.Appreciation
import com.hypergrapher.flove.core.model.rituals.FeelingsState
import com.hypergrapher.flove.core.model.rituals.MyRating
import com.hypergrapher.flove.core.model.rituals.NudgeResult
import com.hypergrapher.flove.core.model.rituals.OwnDayRating
import com.hypergrapher.flove.core.model.rituals.PartnerRating
import com.hypergrapher.flove.core.model.rituals.TonightState
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Count
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import javax.inject.Inject

class SupabaseRitualsDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : RitualsDataSource {
        private val postgrest get() = checkNotNull(supabase.client) { "Backend not configured" }.postgrest

        override suspend fun tonight(): TonightState =
            postgrest.rpc("tonight_state").decodeAs<TonightStateDto>().toModel()

        override suspend fun rateDay(
            rating: Int,
            line: String?,
        ): TonightState =
            postgrest
                .rpc(
                    "rate_day",
                    buildJsonObject {
                        put("p_rating", rating)
                        put("p_line", line?.let(::JsonPrimitive) ?: JsonNull)
                    },
                ).decodeAs<TonightStateDto>()
                .toModel()

        override suspend fun setMood(
            mood: String,
            note: String?,
        ) {
            postgrest.rpc(
                "set_mood",
                buildJsonObject {
                    put("p_mood", mood)
                    put("p_note", note?.let(::JsonPrimitive) ?: JsonNull)
                },
            )
        }

        override suspend fun feelings(): FeelingsState =
            postgrest.rpc("feelings_state").decodeAs<FeelingsStateDto>().toModel()

        override suspend fun clearMood(): FeelingsState =
            postgrest.rpc("clear_mood").decodeAs<FeelingsStateDto>().toModel()

        override suspend fun askFeeling() {
            postgrest.rpc("ask_feeling")
        }

        override suspend fun sendAppreciation(body: String) {
            postgrest.rpc("send_appreciation", buildJsonObject { put("p_body", body) })
        }

        override suspend fun heartAppreciation(id: String): Boolean =
            postgrest.rpc("heart_appreciation", buildJsonObject { put("p_id", id) }).decodeAs<Boolean>()

        override suspend fun sendNudge(): NudgeResult = postgrest.rpc("send_nudge").decodeAs<NudgeResultDto>().toModel()

        override suspend fun nudgesSentToday(
            userId: String,
            day: LocalDate,
        ): Int =
            postgrest
                .from("nudges")
                .select(Columns.list("id")) {
                    head = true
                    count(Count.EXACT)
                    filter {
                        eq("from_user", userId)
                        eq("day", day.toString())
                    }
                }.countOrNull()
                ?.toInt() ?: 0

        override suspend fun appreciations(limit: Int): List<Appreciation> =
            postgrest
                .from("appreciations")
                .select {
                    order("created_at", Order.DESCENDING)
                    limit(limit.toLong())
                }.decodeList<AppreciationDto>()
                .map { it.toModel() }

        override suspend fun myRatings(
            userId: String,
            from: LocalDate,
        ): List<OwnDayRating> =
            postgrest
                .from("day_ratings")
                .select {
                    filter {
                        eq("user_id", userId)
                        gte("day", from.toString())
                    }
                }.decodeList<OwnDayRatingDto>()
                .map { it.toModel() }
    }

@Serializable
internal data class MyRatingDto(
    val rating: Int,
    val line: String? = null,
    val mood: String? = null,
)

@Serializable
internal data class PartnerRatingDto(
    val rating: Int,
    val line: String? = null,
)

@Serializable
internal data class FeelingDto(
    val mood: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("expires_at") val expiresAt: String,
) {
    fun toModel() = Feeling(mood = mood, createdAt = parseInstant(createdAt), expiresAt = parseInstant(expiresAt))
}

@Serializable
internal data class FeelingsStateDto(
    val mine: FeelingDto? = null,
    val partner: FeelingDto? = null,
) {
    fun toModel() = FeelingsState(mine = mine?.toModel(), partner = partner?.toModel())
}

@Serializable
internal data class TonightStateDto(
    val day: String,
    @SerialName("my_rating") val myRating: MyRatingDto? = null,
    @SerialName("partner_rated") val partnerRated: Boolean = false,
    @SerialName("partner_rated_at") val partnerRatedAt: String? = null,
    @SerialName("partner_rating") val partnerRating: PartnerRatingDto? = null,
) {
    fun toModel() =
        TonightState(
            day = LocalDate.parse(day),
            myRating = myRating?.let { MyRating(it.rating, it.line) },
            partnerRated = partnerRated,
            partnerRatedAt = partnerRatedAt?.let(::parseInstant),
            partnerRating = partnerRating?.let { PartnerRating(it.rating, it.line) },
        )
}

@Serializable
internal data class IdOnlyDto(
    val id: String,
)

@Serializable
internal data class NudgeResultDto(
    @SerialName("sent_today") val sentToday: Int,
    val limit: Int,
) {
    fun toModel() = NudgeResult(sentToday = sentToday, limit = limit)
}

@Serializable
internal data class OwnDayRatingDto(
    val day: String,
    val rating: Int,
    val line: String? = null,
    val mood: String? = null,
) {
    fun toModel() = OwnDayRating(day = LocalDate.parse(day), rating = rating, line = line, mood = mood)
}

@Serializable
internal data class AppreciationDto(
    val id: String,
    @SerialName("from_user") val fromUser: String,
    @SerialName("to_user") val toUser: String,
    val body: String,
    val day: String,
    @SerialName("hearted_at") val heartedAt: String? = null,
    @SerialName("created_at") val createdAt: String,
) {
    fun toModel() =
        Appreciation(
            id = id,
            fromUser = fromUser,
            toUser = toUser,
            body = body,
            day = LocalDate.parse(day),
            heartedAt = heartedAt?.let(::parseInstant),
            createdAt = parseInstant(createdAt),
        )
}
