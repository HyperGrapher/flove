package com.hypergrapher.flove.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** M12: the cached letter list. Writes come from a full refresh, never from single rows. */
@Dao
interface LettersDao {
    @Query("SELECT * FROM letters ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<LetterEntity>>

    /**
     * The letters to [me] that are delivered and not opened (M6): the feed's Needs you for a delivered row is exactly
     * these. A letter the phone does not know yet, or one I wrote, is never in it.
     */
    @Query("SELECT id FROM letters WHERE status = 'delivered' AND toUser = :me")
    fun observeDeliveredToIds(me: String): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<LetterEntity>)

    @Query("DELETE FROM letters")
    suspend fun deleteAll()

    /** Replaces every cached letter with the server's list. */
    @Transaction
    suspend fun replaceAll(rows: List<LetterEntity>) {
        deleteAll()
        insertAll(rows)
    }

    /**
     * Like [replaceAll], but only while [stillCurrent] is true inside the transaction: a refresh that was running at
     * sign-out must not write the previous couple's letters back. Returns whether it wrote.
     */
    @Transaction
    suspend fun replaceAllIf(
        stillCurrent: () -> Boolean,
        rows: List<LetterEntity>,
    ): Boolean {
        if (!stillCurrent()) return false
        replaceAll(rows)
        return true
    }
}
