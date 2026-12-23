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
        deleteFeelings()
        deleteNextTogether()
    }

    @Query("DELETE FROM partner_feelings")
    suspend fun deleteFeelings()

    @Query("DELETE FROM next_together")
    suspend fun deleteNextTogether()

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

/** A daily item a feed row points at: its text and whether it still waits for my answer (review M08 H2, M3). */
data class FeedItemInfo(
    val itemId: String,
    val prompt: String,
    val open: Boolean,
)

@Dao
interface FeedStateDao {
    /** Read marks of the events in the feed window only (review M08 M8): the table can hold every event ever read. */
    @Query(
        "SELECT eventId FROM feed_reads WHERE eventId IN " +
            "(SELECT id FROM feed_events WHERE coupleId = :coupleId AND silent = 0 " +
            "ORDER BY createdAt DESC, id DESC LIMIT :limit)",
    )
    fun observeReadIds(
        coupleId: String,
        limit: Int,
    ): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markRead(rows: List<FeedReadEntity>)

    /** Cached events of the couple that are not read yet (what "Mark all as read" is about to mark). */
    @Query(
        "SELECT id FROM feed_events WHERE coupleId = :coupleId AND id NOT IN (SELECT eventId FROM feed_reads)",
    )
    suspend fun unreadIds(coupleId: String): List<String>

    @Query("DELETE FROM feed_reads WHERE eventId IN (:ids)")
    suspend fun unmarkRead(ids: List<String>)

    /** Marks sent to the server are remembered, so they are not sent twice. */
    @Query("UPDATE feed_reads SET synced = 1 WHERE eventId IN (:ids)")
    suspend fun setSynced(ids: List<String>)

    @Query("UPDATE feed_reads SET synced = 1")
    suspend fun setAllSynced()

    /** Marks the server does not know yet, oldest first, in the size one RPC takes. */
    @Query("SELECT eventId FROM feed_reads WHERE synced = 0 ORDER BY readAt LIMIT :limit")
    suspend fun unsynced(limit: Int): List<String>

    /** Local read marks of every event about one subject (opening its question reads them all). */
    @Query("SELECT id FROM feed_events WHERE coupleId = :coupleId AND subjectId = :subjectId")
    suspend fun eventIdsOfSubject(
        coupleId: String,
        subjectId: String,
    ): List<String>

    /**
     * The daily items the feed's rows are about, with their text and whether I still owe an answer: the item's own
     * `mine` flag and my stored answers both count.
     */
    @Query(
        "SELECT i.itemId AS itemId, i.prompt AS prompt, " +
            "(i.mine = 0 AND NOT EXISTS (SELECT 1 FROM answers a WHERE a.setId = i.setId " +
            "AND a.questionId = i.questionId AND a.userId = :me)) AS open " +
            "FROM daily_items i WHERE i.itemId IN (SELECT subjectId FROM feed_events " +
            "WHERE coupleId = :coupleId AND silent = 0 AND subjectId IS NOT NULL " +
            "ORDER BY createdAt DESC, id DESC LIMIT :limit)",
    )
    fun observeItemInfo(
        me: String,
        coupleId: String,
        limit: Int,
    ): Flow<List<FeedItemInfo>>

    /** Subjects of recent answer events that have no cached daily item (their set must be fetched). */
    @Query(
        "SELECT DISTINCT subjectId FROM feed_events WHERE coupleId = :coupleId AND type = 'question_answered' " +
            "AND silent = 0 AND day >= :sinceDay AND subjectId IS NOT NULL " +
            "AND subjectId NOT IN (SELECT itemId FROM daily_items)",
    )
    suspend fun uncachedAnswerSubjects(
        coupleId: String,
        sinceDay: String,
    ): List<String>
}

@Dao
interface FeedEventDao {
    @Query(
        "SELECT * FROM feed_events WHERE coupleId = :coupleId AND silent = 0 " +
            "ORDER BY createdAt DESC, id DESC LIMIT :limit",
    )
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

    @Query("SELECT COUNT(*) > 0 FROM daily_items WHERE itemId = :itemId")
    suspend fun hasItem(itemId: String): Boolean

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

/** M09: my day ratings on this phone. Rows are replaced as a set per refresh, and old days are pruned. */
@Dao
interface RitualsDao {
    @Query("SELECT * FROM my_day_ratings WHERE userId = :userId ORDER BY day DESC")
    fun observeAll(userId: String): Flow<List<MyDayRatingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rows: List<MyDayRatingEntity>)

    @Query("DELETE FROM my_day_ratings WHERE userId = :userId AND day < :before")
    suspend fun pruneBefore(
        userId: String,
        before: String,
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFeeling(row: PartnerFeelingEntity)

    @Query("DELETE FROM partner_feelings WHERE ownerId = :ownerId")
    suspend fun deleteFeeling(ownerId: String)

    /**
     * Keeps what my partner feels (or that they stopped), only while [stillCurrent] is true inside the transaction: a
     * refresh that was running at sign-out must not write into the next account's phone.
     */
    @Transaction
    suspend fun keepFeelingIf(
        stillCurrent: () -> Boolean,
        ownerId: String,
        row: PartnerFeelingEntity?,
    ) {
        if (!stillCurrent()) return
        if (row == null) deleteFeeling(ownerId) else upsertFeeling(row)
    }
}
