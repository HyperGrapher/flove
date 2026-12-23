package com.hypergrapher.flove.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.rituals.Feeling
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * M18: what my partner feels, for the home-screen widget, which reads the phone's storage and never the network.
 * [ownerId] is the account that fetched it, so nobody else's widget can show it.
 */
@Entity(tableName = "partner_feelings")
data class PartnerFeelingEntity(
    @PrimaryKey val ownerId: String,
    val mood: String,
    val createdAt: Long,
    val expiresAt: Long,
)

/** M18: the next time together, for the countdown widget. One row per account, like [PartnerFeelingEntity]. */
@Entity(tableName = "next_together")
data class NextTogetherEntity(
    @PrimaryKey val ownerId: String,
    val eventId: String,
    val title: String,
    val kind: String,
    val allDay: Boolean,
    val startsAt: Long,
    val endsAt: Long?,
)

fun Feeling.toEntity(ownerId: String) =
    PartnerFeelingEntity(ownerId, mood, createdAt.toEpochMilli(), expiresAt.toEpochMilli())

fun PartnerFeelingEntity.toModel() =
    Feeling(mood, Instant.ofEpochMilli(createdAt), Instant.ofEpochMilli(expiresAt))

fun NextTogether.toEntity(ownerId: String) =
    NextTogetherEntity(
        ownerId,
        eventId,
        title,
        kind.key,
        allDay,
        startsAt.toEpochMilli(),
        endsAt?.toEpochMilli(),
    )

fun NextTogetherEntity.toModel() =
    NextTogether(
        eventId = eventId,
        title = title,
        kind = EventKind.fromKey(kind),
        allDay = allDay,
        startsAt = Instant.ofEpochMilli(startsAt),
        endsAt = endsAt?.let(Instant::ofEpochMilli),
    )

/** What only the widgets read; the couple, the profiles and today's questions come from their own tables. */
@Dao
interface WidgetDao {
    @Query("SELECT * FROM partner_feelings WHERE ownerId = :ownerId")
    fun observeFeeling(ownerId: String): Flow<PartnerFeelingEntity?>

    @Query("SELECT * FROM next_together WHERE ownerId = :ownerId")
    fun observeNext(ownerId: String): Flow<NextTogetherEntity?>

    /** When [partnerId] last tapped the heart (epoch microseconds), as far as the feed on this phone goes back. */
    @Query("SELECT MAX(createdAt) FROM feed_events WHERE type = 'nudge_sent' AND actorId = :partnerId")
    fun observeLastNudge(partnerId: String): Flow<Long?>
}
