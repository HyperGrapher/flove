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
interface CoupleDao {
    /** There is at most one couple row: the caller's active couple. */
    @Query("SELECT * FROM couples LIMIT 1")
    fun observeCurrent(): Flow<CoupleEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(couple: CoupleEntity)

    @Query("DELETE FROM couples")
    suspend fun clear()
}

@Dao
interface FeedEventDao {
    @Query("SELECT * FROM feed_events WHERE coupleId = :coupleId ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(
        coupleId: String,
        limit: Int,
    ): Flow<List<FeedEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(events: List<FeedEventEntity>)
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
