package com.hypergrapher.flove.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** A memory's id and title, as the feed shows them. */
data class MemoryTitle(
    val id: String,
    val title: String,
)

/** M11: the couple's memories, newest first. Writes come from a full refresh, never from single rows. */
@Dao
@Suppress("TooManyFunctions") // one table family; replaceAllIf is the guarded variant of replaceAll
interface MemoriesDao {
    @Transaction
    @Query("SELECT * FROM memories ORDER BY happenedOn DESC, createdAt DESC")
    fun observeAll(): Flow<List<MemoryWithParts>>

    /** Titles and ids only, for the feed's rows (cheap to observe while the feed changes). */
    @Query("SELECT id, title FROM memories")
    fun observeTitles(): Flow<List<MemoryTitle>>

    /** The memories I have written my side of. */
    @Query("SELECT memoryId FROM memory_sides WHERE userId = :userId")
    fun observeSidedIds(userId: String): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemories(rows: List<MemoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhotos(rows: List<MemoryPhotoEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSides(rows: List<MemorySideEntity>)

    @Query("DELETE FROM memory_sides")
    suspend fun deleteSides()

    @Query("DELETE FROM memory_photos")
    suspend fun deletePhotos()

    @Query("DELETE FROM memories")
    suspend fun deleteMemories()

    /** Replaces every cached memory with the server's list. Children go first: foreign keys are not enforced here. */
    @Transaction
    suspend fun replaceAll(
        memories: List<MemoryEntity>,
        photos: List<MemoryPhotoEntity>,
        sides: List<MemorySideEntity>,
    ) {
        deleteSides()
        deletePhotos()
        deleteMemories()
        insertMemories(memories)
        insertPhotos(photos)
        insertSides(sides)
    }

    /**
     * Like [replaceAll], but only while [stillCurrent] is true inside the transaction: a refresh that was running at
     * sign-out must not write the previous couple's memories back (review M11 M8). Returns whether it wrote.
     */
    @Transaction
    suspend fun replaceAllIf(
        stillCurrent: () -> Boolean,
        memories: List<MemoryEntity>,
        photos: List<MemoryPhotoEntity>,
        sides: List<MemorySideEntity>,
    ): Boolean {
        if (!stillCurrent()) return false
        replaceAll(memories, photos, sides)
        return true
    }
}
