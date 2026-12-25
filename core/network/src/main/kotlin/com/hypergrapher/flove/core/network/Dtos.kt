package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.Couple
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.Profile
import com.hypergrapher.flove.core.model.feed.CoupleDay
import com.hypergrapher.flove.core.model.feed.PendingDayRule
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

internal fun parseInstant(value: String): Instant = OffsetDateTime.parse(value).toInstant()

@Serializable
internal data class ProfileDto(
    val id: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_path") val avatarPath: String? = null,
    val birthday: String? = null,
    val locale: String = "en",
    val timezone: String = "UTC",
    @SerialName("love_language") val loveLanguage: String? = null,
    @SerialName("relationship_type") val relationshipType: String? = null,
    @SerialName("living_situation") val livingSituation: String? = null,
    @SerialName("onboarding_step") val onboardingStep: Int = 0,
    @SerialName("is_tester") val isTester: Boolean = false,
    @SerialName("last_active_at") val lastActiveAt: String? = null,
    @SerialName("together_since") val togetherSince: String? = null,
) {
    fun toModel() =
        Profile(
            id = id,
            displayName = displayName,
            avatarPath = avatarPath,
            birthday = birthday?.let(LocalDate::parse),
            locale = locale,
            timezone = timezone,
            loveLanguage = loveLanguage,
            relationshipType = relationshipType,
            livingSituation = livingSituation,
            onboardingStep = onboardingStep,
            isTester = isTester,
            lastActiveAt = lastActiveAt?.let(::parseInstant),
            togetherSince = togetherSince?.let(LocalDate::parse),
        )
}

/**
 * Only the columns the app may write directly (the database refuses the rest). Null fields are omitted.
 * `locale`, `timezone` and `onboarding_step` go through their own functions (review H1, L5).
 */
@Serializable
internal data class ProfilePatchDto(
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_path") val avatarPath: String? = null,
    val birthday: String? = null,
    @SerialName("love_language") val loveLanguage: String? = null,
    @SerialName("relationship_type") val relationshipType: String? = null,
    @SerialName("living_situation") val livingSituation: String? = null,
)

@Serializable
internal data class CoupleDto(
    val id: String,
    val timezone: String,
    @SerialName("day_start") val dayStart: Int = 0,
    @SerialName("together_since") val togetherSince: String? = null,
    val status: String = "active",
    @SerialName("premium_source") val premiumSource: String = "none",
    @SerialName("premium_until") val premiumUntil: String? = null,
    @SerialName("pending_day_start") val pendingDayStart: Int? = null,
    @SerialName("pending_timezone") val pendingTimezone: String? = null,
    @SerialName("pending_from") val pendingFrom: String? = null,
    @SerialName("pending_day") val pendingDay: String? = null,
    @SerialName("our_song_id") val ourSongId: String? = null,
) {
    private fun pending(): PendingDayRule? {
        if (pendingFrom == null || pendingDay == null) return null
        return PendingDayRule(
            zone = CoupleDay.zoneOf(pendingTimezone ?: timezone),
            dayStart = pendingDayStart ?: dayStart,
            from = parseInstant(pendingFrom),
            day = LocalDate.parse(pendingDay),
        )
    }

    fun toModel() =
        Couple(
            id = id,
            timezone = timezone,
            dayStart = dayStart,
            togetherSince = togetherSince?.let(LocalDate::parse),
            active = status == "active",
            premiumSource =
                when (premiumSource) {
                    "test" -> PremiumSource.Test
                    "play" -> PremiumSource.Play
                    else -> PremiumSource.None
                },
            premiumUntil = premiumUntil?.let(::parseInstant),
            pending = pending(),
            ourSongId = ourSongId,
        )
}

/** `get_my_couple`: the couple row and the partner's profile. */
@Serializable
internal data class MyCoupleDto(
    val couple: CoupleDto,
    @SerialName("partner_id") val partnerId: String? = null,
    val partner: ProfileDto? = null,
)

@Serializable
internal data class FeedEventDto(
    val id: String,
    @SerialName("couple_id") val coupleId: String,
    @SerialName("actor_id") val actorId: String? = null,
    val type: String,
    @SerialName("subject_type") val subjectType: String? = null,
    @SerialName("subject_id") val subjectId: String? = null,
    val day: String,
    val payload: JsonElement = JsonObject(emptyMap()),
    val silent: Boolean = false,
    @SerialName("created_at") val createdAt: String,
) {
    fun toModel() =
        FeedEvent(
            id = id,
            coupleId = coupleId,
            actorId = actorId,
            type = type,
            subjectType = subjectType,
            subjectId = subjectId,
            day = LocalDate.parse(day),
            payloadJson = payload.toString(),
            silent = silent,
            createdAt = parseInstant(createdAt),
        )
}

@Serializable
internal data class InviteDto(
    val code: String,
    @SerialName("expires_at") val expiresAt: String,
)

/** Result of `preview_invite` / `accept_invite`: either the data, or an `error` that counted as a failed try. */
@Serializable
internal data class InviteReplyDto(
    val error: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_path") val avatarPath: String? = null,
    @SerialName("couple_id") val coupleId: String? = null,
)

@Serializable
internal data class DevPartnerStatusDto(
    val exists: Boolean = false,
    val paired: Boolean = false,
    val real: Boolean = false,
    val pending: List<String> = emptyList(),
)

@Serializable
internal data class DevActionDto(
    val action: String = "",
    val result: String = "",
    @SerialName("memory_id") val memoryId: String? = null,
    @SerialName("round_id") val roundId: String? = null,
    val path: String? = null,
)

@Serializable
internal data class DevEverythingDto(
    val done: List<DevActionDto> = emptyList(),
)

@Serializable
internal data class DailyItemDto(
    @SerialName("item_id") val itemId: String,
    val position: Int,
    @SerialName("question_id") val questionId: String,
    val key: String,
    val kind: String,
    val prompt: String,
    val options: List<String>? = null,
    val mine: Boolean = false,
    val theirs: Boolean = false,
)

@Serializable
internal data class DailySetDto(
    @SerialName("set_id") val setId: String,
    val day: String,
    @SerialName("next_day_start") val nextDayStart: String,
    val items: List<DailyItemDto> = emptyList(),
) {
    fun toModel() =
        com.hypergrapher.flove.core.model.DailySet(
            id = setId,
            day = LocalDate.parse(day),
            nextDayStart = parseInstant(nextDayStart),
            items =
                items.map {
                    com.hypergrapher.flove.core.model.DailyItem(
                        itemId = it.itemId,
                        setId = setId,
                        position = it.position,
                        questionId = it.questionId,
                        key = it.key,
                        kind =
                            com.hypergrapher.flove.core.model.QuestionKind
                                .fromWire(it.kind),
                        prompt = it.prompt,
                        options = it.options.orEmpty(),
                        mine = it.mine,
                        theirs = it.theirs,
                    )
                },
        )
}

@Serializable
internal data class AnswerDto(
    @SerialName("set_id") val setId: String,
    @SerialName("question_id") val questionId: String,
    @SerialName("user_id") val userId: String,
    val choice: Int? = null,
    @SerialName("text_value") val textValue: String? = null,
) {
    fun toModel() =
        com.hypergrapher.flove.core.model
            .Answer(setId, questionId, userId, choice, textValue)
}

@Serializable
internal data class ThreadMessageDto(
    val id: String,
    @SerialName("subject_id") val subjectId: String,
    @SerialName("author_id") val authorId: String,
    val body: String,
    @SerialName("created_at") val createdAt: String,
) {
    fun toModel() =
        com.hypergrapher.flove.core.model
            .ThreadMessage(id, subjectId, authorId, body, parseInstant(createdAt))
}

/** Reply of `post_thread_message`. */
@Serializable
internal data class PostedMessageDto(
    val id: String,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
internal data class HistoryAnswerDto(
    val choice: Int? = null,
    val text: String? = null,
)

@Serializable
internal data class HistoryItemDto(
    @SerialName("item_id") val itemId: String,
    @SerialName("question_id") val questionId: String,
    val key: String,
    val kind: String,
    val prompt: String,
    val options: List<String>? = null,
    val mine: HistoryAnswerDto = HistoryAnswerDto(),
    val theirs: HistoryAnswerDto = HistoryAnswerDto(),
)

@Serializable
internal data class HistoryDayDto(
    @SerialName("set_id") val setId: String,
    val day: String,
    val items: List<HistoryItemDto> = emptyList(),
) {
    fun toModel() =
        com.hypergrapher.flove.core.model.HistoryDay(
            setId = setId,
            day = LocalDate.parse(day),
            items =
                items.map {
                    com.hypergrapher.flove.core.model.HistoryItem(
                        itemId = it.itemId,
                        questionId = it.questionId,
                        key = it.key,
                        kind =
                            com.hypergrapher.flove.core.model.QuestionKind
                                .fromWire(it.kind),
                        prompt = it.prompt,
                        options = it.options.orEmpty(),
                        mine =
                            com.hypergrapher.flove.core.model
                                .HistoryAnswer(it.mine.choice, it.mine.text),
                        theirs =
                            com.hypergrapher.flove.core.model
                                .HistoryAnswer(it.theirs.choice, it.theirs.text),
                    )
                },
        )
}

@Serializable
internal data class TestPremiumDto(
    val source: String,
    val changed: Boolean = false,
)

@Serializable
internal data class NotificationPrefsDto(
    val types: Map<String, Boolean> = emptyMap(),
    @SerialName("quiet_start") val quietStart: Int? = null,
    @SerialName("quiet_end") val quietEnd: Int? = null,
    @SerialName("ritual_reminder") val ritualReminder: Int? = null,
)

@Serializable
internal data class TestPushDto(
    val devices: Int = 0,
)

@Serializable
internal data class PushTokenIdDto(
    val id: String,
)

@Serializable
internal data class DevNewDayDto(
    val emitted: Boolean = false,
)
