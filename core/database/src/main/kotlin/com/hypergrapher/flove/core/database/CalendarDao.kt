package com.hypergrapher.flove.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** M13: the cached event list. Writes come from a full refresh, never from single rows. */
@Dao
interface CalendarDao {
    @Query("SELECT * FROM calendar_events")
    fun observeAll(): Flow<List<CalendarEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<CalendarEventEntity>)

    @Query("DELETE FROM calendar_events")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNext(row: NextTogetherEntity)

    @Query("DELETE FROM next_together")
    suspend fun deleteNext()

    /** Replaces every cached event with the server's list. */
    @Transaction
    suspend fun replaceAll(rows: List<CalendarEventEntity>) {
        deleteAll()
        insertAll(rows)
    }

    /**
     * Like [replaceAll], but only while [stillCurrent] is true inside the transaction: a refresh that was running at
     * sign-out must not write the previous couple's events back. [next] is the next time together, for the widget.
     * Returns whether it wrote.
     */
    @Transaction
    suspend fun replaceAllIf(
        stillCurrent: () -> Boolean,
        rows: List<CalendarEventEntity>,
        next: NextTogetherEntity? = null,
    ): Boolean {
        if (!stillCurrent()) return false
        replaceAll(rows)
        deleteNext()
        if (next != null) insertNext(next)
        return true
    }
}
