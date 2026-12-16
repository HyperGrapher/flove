package com.hypergrapher.flove.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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
