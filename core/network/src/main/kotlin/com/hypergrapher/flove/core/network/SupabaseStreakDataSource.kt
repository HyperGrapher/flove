package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.streak.CoupleStats
import com.hypergrapher.flove.core.model.streak.StreakDay
import com.hypergrapher.flove.core.model.streak.StreakDayStatus
import com.hypergrapher.flove.core.model.streak.StreakState
import com.hypergrapher.flove.core.model.streak.StreakToday
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import javax.inject.Inject

class SupabaseStreakDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : StreakDataSource {
        private val postgrest get() = checkNotNull(supabase.client) { "Backend not configured" }.postgrest

        override suspend fun state(): StreakState = postgrest.rpc("streak_state").decodeAs<StreakStateDto>().toModel()

        override suspend fun stats(): CoupleStats = postgrest.rpc("couple_stats").decodeAs<CoupleStatsDto>().toModel()
    }

@Serializable
internal data class StreakDayDto(
    val day: String,
    val status: String? = null,
) {
    fun toModel() =
        StreakDay(
            day = LocalDate.parse(day),
            status =
                when (status) {
                    "done" -> StreakDayStatus.Done
                    "frozen" -> StreakDayStatus.Frozen
                    "missed" -> StreakDayStatus.Missed
                    else -> null
                },
        )
}

@Serializable
internal data class StreakTodayDto(
    val day: String,
    @SerialName("me_done") val meDone: Boolean = false,
    @SerialName("partner_done") val partnerDone: Boolean = false,
    val done: Boolean = false,
) {
    fun toModel() =
        StreakToday(day = LocalDate.parse(day), meDone = meDone, partnerDone = partnerDone, done = done)
}

@Serializable
internal data class StreakStateDto(
    val current: Int = 0,
    val longest: Int = 0,
    @SerialName("freezes_left") val freezesLeft: Int = 0,
    @SerialName("freezes_max") val freezesMax: Int = 1,
    val days: List<StreakDayDto> = emptyList(),
    val today: StreakTodayDto,
) {
    fun toModel() =
        StreakState(
            current = current,
            longest = longest,
            freezesLeft = freezesLeft,
            freezesMax = freezesMax,
            days = days.map { it.toModel() },
            today = today.toModel(),
        )
}

@Serializable
internal data class CoupleStatsDto(
    @SerialName("questions_revealed") val questionsRevealed: Int = 0,
    @SerialName("answers_compared") val answersCompared: Int = 0,
    @SerialName("answers_matched") val answersMatched: Int = 0,
    @SerialName("days_rated_together") val daysRatedTogether: Int = 0,
    @SerialName("notes_in_jar") val notesInJar: Int = 0,
) {
    fun toModel() =
        CoupleStats(
            questionsRevealed = questionsRevealed,
            answersCompared = answersCompared,
            answersMatched = answersMatched,
            daysRatedTogether = daysRatedTogether,
            notesInJar = notesInJar,
        )
}
