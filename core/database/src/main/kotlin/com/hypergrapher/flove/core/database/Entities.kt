package com.hypergrapher.flove.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.hypergrapher.flove.core.model.Couple
import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.Profile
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
    )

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
        createdAt = createdAt.toEpochMilli(),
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
        createdAt = Instant.ofEpochMilli(createdAt),
    )
