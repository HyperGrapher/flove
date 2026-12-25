package com.hypergrapher.flove.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.hypergrapher.flove.core.model.Answer
import com.hypergrapher.flove.core.model.Couple
import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.DailyItem
import com.hypergrapher.flove.core.model.DailySet
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.Profile
import com.hypergrapher.flove.core.model.QuestionKind
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.feed.CoupleDay
import com.hypergrapher.flove.core.model.feed.PendingDayRule
import java.time.Instant
import java.time.LocalDate

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val avatarPath: String?,
    val birthday: String?,
    val locale: String,
    val timezone: String,
    val loveLanguage: String?,
    val relationshipType: String?,
    val livingSituation: String?,
    val onboardingStep: Int,
    val isTester: Boolean,
    val lastActiveAt: Long?,
    val togetherSince: String?,
)

@Entity(tableName = "couples")
data class CoupleEntity(
    @PrimaryKey val id: String,
    val timezone: String,
    val dayStart: Int,
    val togetherSince: String?,
    val active: Boolean,
    val premiumSource: String,
    val premiumUntil: Long?,
    val partnerId: String?,
    val pendingDayStart: Int? = null,
    val pendingTimezone: String? = null,
    val pendingFrom: Long? = null,
    val pendingDay: String? = null,
    val ourSongId: String? = null,
)

@Entity(
    tableName = "feed_events",
    indices = [Index(value = ["coupleId", "createdAt"])],
)
data class FeedEventEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val actorId: String?,
    val type: String,
    val subjectType: String?,
    val subjectId: String?,
    val day: String,
    val payloadJson: String,
    val silent: Boolean,
    val createdAt: Long,
)

fun Profile.toEntity() =
    ProfileEntity(
        id = id,
        displayName = displayName,
        avatarPath = avatarPath,
        birthday = birthday?.toString(),
        locale = locale,
        timezone = timezone,
        loveLanguage = loveLanguage,
        relationshipType = relationshipType,
        livingSituation = livingSituation,
        onboardingStep = onboardingStep,
        isTester = isTester,
        lastActiveAt = lastActiveAt?.toEpochMilli(),
        togetherSince = togetherSince?.toString(),
    )

fun ProfileEntity.toModel() =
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
        lastActiveAt = lastActiveAt?.let(Instant::ofEpochMilli),
        togetherSince = togetherSince?.let(LocalDate::parse),
    )

fun CoupleSnapshot.toEntity() =
    CoupleEntity(
        id = couple.id,
        timezone = couple.timezone,
        dayStart = couple.dayStart,
        togetherSince = couple.togetherSince?.toString(),
        active = couple.active,
        premiumSource = couple.premiumSource.name,
        premiumUntil = couple.premiumUntil?.toEpochMilli(),
        partnerId = partnerId,
        pendingDayStart = couple.pending?.dayStart,
        pendingTimezone = couple.pending?.zone?.id,
        pendingFrom = couple.pending?.from?.toEpochMilli(),
        pendingDay = couple.pending?.day?.toString(),
        ourSongId = couple.ourSongId,
    )

private fun CoupleEntity.pendingRule(): PendingDayRule? {
    val from = pendingFrom ?: return null
    val day = pendingDay ?: return null
    return PendingDayRule(
        CoupleDay.zoneOf(pendingTimezone),
        pendingDayStart ?: dayStart,
        Instant.ofEpochMilli(from),
        LocalDate.parse(day),
    )
}

fun CoupleEntity.toSnapshot() =
    CoupleSnapshot(
        couple =
            Couple(
                id = id,
                timezone = timezone,
                dayStart = dayStart,
                togetherSince = togetherSince?.let(LocalDate::parse),
                active = active,
                premiumSource = PremiumSource.entries.firstOrNull { it.name == premiumSource } ?: PremiumSource.None,
                premiumUntil = premiumUntil?.let(Instant::ofEpochMilli),
                pending = pendingRule(),
                ourSongId = ourSongId,
            ),
        partnerId = partnerId,
    )

fun FeedEvent.toEntity() =
    FeedEventEntity(
        id = id,
        coupleId = coupleId,
        actorId = actorId,
        type = type,
        subjectType = subjectType,
        subjectId = subjectId,
        day = day.toString(),
        payloadJson = payloadJson,
        silent = silent,
        createdAt = createdAt.toEpochMicros(),
    )

fun FeedEventEntity.toModel() =
    FeedEvent(
        id = id,
        coupleId = coupleId,
        actorId = actorId,
        type = type,
        subjectType = subjectType,
        subjectId = subjectId,
        day = LocalDate.parse(day),
        payloadJson = payloadJson,
        silent = silent,
        createdAt = instantOfEpochMicros(createdAt),
    )

/** M05: today's set (older sets stay until sign-out; the newest day is "today"). */
@Entity(tableName = "daily_sets")
data class DailySetEntity(
    @PrimaryKey val id: String,
    val day: String,
    val nextDayStart: Long,
)

@Entity(
    tableName = "daily_items",
    indices = [Index(value = ["setId", "position"])],
)
data class DailyItemEntity(
    @PrimaryKey val itemId: String,
    val setId: String,
    val position: Int,
    val questionId: String,
    val key: String,
    val kind: String,
    val prompt: String,
    /** Options joined with the unit separator U+001F; empty for yes/no and write. */
    val options: String,
    val mine: Boolean,
    val theirs: Boolean,
)

@Entity(
    tableName = "answers",
    indices = [Index(value = ["setId", "questionId"])],
)
data class AnswerEntity(
    /** `setId:questionId:userId`. */
    @PrimaryKey val id: String,
    val setId: String,
    val questionId: String,
    val userId: String,
    val choice: Int?,
    val text: String?,
)

@Entity(
    tableName = "thread_messages",
    indices = [Index(value = ["subjectId", "createdAt"])],
)
data class ThreadMessageEntity(
    @PrimaryKey val id: String,
    val subjectId: String,
    val authorId: String,
    val body: String,
    val createdAt: Long,
)

private const val OPTION_SEPARATOR = "\u001F"

fun DailySet.toEntity() = DailySetEntity(id, day.toString(), nextDayStart.toEpochMilli())

fun DailyItem.toEntity() =
    DailyItemEntity(
        itemId = itemId,
        setId = setId,
        position = position,
        questionId = questionId,
        key = key,
        kind = kind.wire,
        prompt = prompt,
        options = options.joinToString(OPTION_SEPARATOR),
        mine = mine,
        theirs = theirs,
    )

fun DailyItemEntity.toModel() =
    DailyItem(
        itemId = itemId,
        setId = setId,
        position = position,
        questionId = questionId,
        key = key,
        kind = QuestionKind.fromWire(kind),
        prompt = prompt,
        options = if (options.isEmpty()) emptyList() else options.split(OPTION_SEPARATOR),
        mine = mine,
        theirs = theirs,
    )

fun DailySetEntity.toModel(items: List<DailyItemEntity>) =
    DailySet(
        id,
        LocalDate.parse(day),
        Instant.ofEpochMilli(nextDayStart),
        items
            .sortedBy {
                it.position
            }.map { it.toModel() },
    )

fun Answer.toEntity() = AnswerEntity("$setId:$questionId:$userId", setId, questionId, userId, choice, text)

fun AnswerEntity.toModel() = Answer(setId, questionId, userId, choice, text)

fun ThreadMessage.toEntity() = ThreadMessageEntity(id, subjectId, authorId, body, createdAt.toEpochMilli())

fun ThreadMessageEntity.toModel() = ThreadMessage(id, subjectId, authorId, body, Instant.ofEpochMilli(createdAt))

private const val MICROS_PER_SECOND = 1_000_000L
private const val NANOS_PER_MICRO = 1_000L

/** Feed timestamps are stored with the server's microsecond precision (review M11). */
fun Instant.toEpochMicros(): Long = epochSecond * MICROS_PER_SECOND + nano / NANOS_PER_MICRO

fun instantOfEpochMicros(micros: Long): Instant =
    Instant.ofEpochSecond(
        Math.floorDiv(micros, MICROS_PER_SECOND),
        Math.floorMod(micros, MICROS_PER_SECOND) * NANOS_PER_MICRO,
    )

/** M08: this phone's read marks for feed events (per user; the server keeps the same rows in `feed_reads`). */
@Entity(tableName = "feed_reads")
data class FeedReadEntity(
    @PrimaryKey val eventId: String,
    val readAt: Long,
    /** False until the server has been told (review M08 M6); unsent marks are retried with the next call. */
    @ColumnInfo(defaultValue = "0") val synced: Boolean = false,
)

/**
 * M09: my own day ratings for the last days, so "Needs you" for the partner's rating knows which days I rated on this
 * phone. Kept per signed-in user; the repository refreshes today and yesterday from the server.
 */
@Entity(tableName = "my_day_ratings", primaryKeys = ["userId", "day"])
data class MyDayRatingEntity(
    val userId: String,
    /** The couple day as `yyyy-MM-dd`. */
    val day: String,
    val rating: Int,
    val line: String?,
    val mood: String?,
)
