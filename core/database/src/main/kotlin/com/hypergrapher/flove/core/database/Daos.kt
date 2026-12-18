package com.hypergrapher.flove.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles WHERE id = :id")
    fun observe(id: String): Flow<ProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ProfileEntity)
}

@Dao
@Suppress("TooManyFunctions") // the couple-scoped cache is wiped and replaced in one place (review M8)
interface CoupleDao {
    /** The couple rows (at most one). Use [currentFor] to pick the signed-in user's couple. */
    @Query("SELECT * FROM couples")
    fun observeAll(): Flow<List<CoupleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(couple: CoupleEntity)

    /** Exactly one couple row remains afterwards, so a new pairing never leaves the old couple behind (review M8). */
    @Transaction
    suspend fun replace(couple: CoupleEntity) {
        clear()
        upsert(couple)
    }

    @Query("DELETE FROM couples")
    suspend fun clear()

    /**
     * Forgets everything that belonged to the couple that is gone: its feed, questions, answers and thread, and the
     * ex-partner's profile. My own profile stays (review M8).
     */
    @Transaction
    suspend fun clearCoupleScoped(me: String) {
        deleteFeed()
        deleteThread()
        deleteAnswers()
        deleteItems()
        deleteSets()
        deleteOtherProfiles(me)
    }

    @Query("DELETE FROM feed_events")
    suspend fun deleteFeed()

    @Query("DELETE FROM thread_messages")
    suspend fun deleteThread()

    @Query("DELETE FROM answers")
    suspend fun deleteAnswers()

    @Query("DELETE FROM daily_items")
    suspend fun deleteItems()

    @Query("DELETE FROM daily_sets")
    suspend fun deleteSets()

    @Query("DELETE FROM profiles WHERE id <> :me")
    suspend fun deleteOtherProfiles(me: String)
}

/** A question of one set the phone's user answered: what the feed's "Needs you" rule compares with. */
data class AnsweredRow(
    val setId: String,
    val questionKey: String,
)

@Dao
interface FeedStateDao {
    @Query("SELECT eventId FROM feed_reads")
    fun observeReadIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markRead(rows: List<FeedReadEntity>)

    /** Every event of the couple that is not read yet is marked read (the top bar's "Mark all as read"). */
    @Query(
        "INSERT OR IGNORE INTO feed_reads (eventId, readAt) " +
            "SELECT id, :readAt FROM feed_events WHERE coupleId = :coupleId",
    )
    suspend fun markAllRead(
        coupleId: String,
        readAt: Long,
    )

    /** The questions I have answered, by set and question key (the key is what feed payloads carry). */
    @Query(
        "SELECT a.setId AS setId, i.key AS questionKey FROM answers a " +
            "INNER JOIN daily_items i ON i.setId = a.setId AND i.questionId = a.questionId WHERE a.userId = :me",
    )
    fun observeAnswered(me: String): Flow<List<AnsweredRow>>
}

@Dao
interface FeedEventDao {
    @Query("SELECT * FROM feed_events WHERE coupleId = :coupleId ORDER BY createdAt DESC, id DESC LIMIT :limit")
    fun observeRecent(
        coupleId: String,
        limit: Int,
    ): Flow<List<FeedEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(events: List<FeedEventEntity>)

    /** How many of these events are already cached (the feed pages until it meets what the phone has). */
    @Query("SELECT COUNT(*) FROM feed_events WHERE coupleId = :coupleId")
    suspend fun count(coupleId: String): Int

    @Query("SELECT COUNT(*) FROM feed_events WHERE id IN (:ids)")
    suspend fun countCached(ids: List<String>): Int
}

@Suppress("TooManyFunctions") // one DAO for the sets, answers and thread of the daily questions
@Dao
interface QuestionsDao {
    /** The newest set is today's. */
    @Query("SELECT * FROM daily_sets ORDER BY day DESC LIMIT 1")
    fun observeLatestSet(): Flow<DailySetEntity?>

    @Query("SELECT * FROM daily_items WHERE setId = :setId ORDER BY position")
    fun observeItems(setId: String): Flow<List<DailyItemEntity>>

    @Query("SELECT * FROM daily_items WHERE itemId = :itemId")
    fun observeItem(itemId: String): Flow<DailyItemEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSet(set: DailySetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<DailyItemEntity>)

    @Query("DELETE FROM daily_items WHERE setId = :setId")
    suspend fun deleteItems(setId: String)

    @Transaction
    suspend fun replaceSet(
        set: DailySetEntity,
        items: List<DailyItemEntity>,
    ) {
        upsertSet(set)
        deleteItems(set.id)
        upsertItems(items)
    }

    @Query("UPDATE daily_items SET mine = :mine WHERE setId = :setId AND questionId = :questionId")
    suspend fun setMine(
        setId: String,
        questionId: String,
        mine: Boolean,
    )

    @Query("DELETE FROM answers WHERE id = :id")
    suspend fun deleteAnswer(id: String)

    @Query("SELECT * FROM answers WHERE setId = :setId AND questionId = :questionId")
    fun observeAnswers(
        setId: String,
        questionId: String,
    ): Flow<List<AnswerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnswers(answers: List<AnswerEntity>)

    @Query("SELECT * FROM thread_messages WHERE subjectId = :itemId ORDER BY createdAt, id")
    fun observeThread(itemId: String): Flow<List<ThreadMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<ThreadMessageEntity>)
}

/**
 * My couple among the cached rows. A row whose partner is [me] was cached for somebody else's session on this phone
 * (the partner's account, for example) and is never shown as mine (review H2). The cache is also wiped when the user
 * changes; this is the second line of defence.
 */
fun List<CoupleEntity>.currentFor(me: String): CoupleEntity? = firstOrNull { it.partnerId != me }
