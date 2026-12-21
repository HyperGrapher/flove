package com.hypergrapher.flove.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.hypergrapher.flove.core.model.letters.Letter
import com.hypergrapher.flove.core.model.letters.LetterOccasion
import com.hypergrapher.flove.core.model.letters.LetterStatus
import com.hypergrapher.flove.core.model.letters.LetterTrigger

/**
 * M12: a letter as `letter_list` shows it, cached so the list and the feed work offline. The text is never cached: it
 * is read when a letter opens (docs/design/02-backend.md 4.8). The server's list replaces the whole table on refresh.
 */
@Entity(tableName = "letters")
data class LetterEntity(
    @PrimaryKey val id: String,
    val fromUser: String,
    val toUser: String,
    val title: String,
    val occasion: String,
    val triggerKind: String,
    /** Epoch microseconds, like the rest of the cache; null unless the letter opens at a time. */
    val openAt: Long?,
    /** The moods that open the letter, comma-separated (mood keys have no commas). */
    val triggerMoods: String,
    val status: String,
    val sealedAt: Long?,
    val deliveredAt: Long?,
    val openedAt: Long?,
    val createdAt: Long,
)

fun Letter.toEntity() =
    LetterEntity(
        id = id,
        fromUser = fromUser,
        toUser = toUser,
        title = title,
        occasion = occasion.key,
        triggerKind = trigger.key,
        openAt = openAt?.toEpochMicros(),
        triggerMoods = triggerMoods.joinToString(","),
        status = status.key,
        sealedAt = sealedAt?.toEpochMicros(),
        deliveredAt = deliveredAt?.toEpochMicros(),
        openedAt = openedAt?.toEpochMicros(),
        createdAt = createdAt.toEpochMicros(),
    )

fun LetterEntity.toModel() =
    Letter(
        id = id,
        fromUser = fromUser,
        toUser = toUser,
        title = title,
        occasion = LetterOccasion.fromKey(occasion) ?: LetterOccasion.Anytime,
        trigger = LetterTrigger.fromKey(triggerKind),
        openAt = openAt?.let(::instantOfEpochMicros),
        triggerMoods = triggerMoods.split(',').filter { it.isNotBlank() },
        status = LetterStatus.fromKey(status),
        sealedAt = sealedAt?.let(::instantOfEpochMicros),
        deliveredAt = deliveredAt?.let(::instantOfEpochMicros),
        openedAt = openedAt?.let(::instantOfEpochMicros),
        createdAt = instantOfEpochMicros(createdAt),
    )
