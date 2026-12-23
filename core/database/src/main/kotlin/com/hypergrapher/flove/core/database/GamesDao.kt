package com.hypergrapher.flove.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** M14: Explore, the open rounds and the answers waiting to be sent. */
@Dao
@Suppress("TooManyFunctions") // documents and the answer queue change in one transaction
interface GamesDao {
    @Query("SELECT json FROM game_documents WHERE `key` = :key")
    fun observeDocument(key: String): Flow<String?>

    @Query("SELECT json FROM game_documents WHERE `key` = :key")
    suspend fun document(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(document: GameDocumentEntity)

    @Query("DELETE FROM game_documents WHERE `key` = :key")
    suspend fun remove(key: String)

    /** Drops cached rounds that are not in [keep] and were last written before [before] (review M14 L7). */
    @Query("DELETE FROM game_documents WHERE `key` LIKE 'round:%' AND `key` NOT IN (:keep) AND writtenAt < :before")
    suspend fun pruneRounds(
        keep: List<String>,
        before: Long,
    )

    /** Drops the check-in drafts that are not in [keep]: their week is over (review M16 L7). */
    @Query("DELETE FROM game_documents WHERE `key` LIKE 'checkin-draft:%' AND `key` NOT IN (:keep)")
    suspend fun pruneDrafts(keep: List<String>)

    @Query("DELETE FROM game_documents")
    suspend fun clearDocuments()

    @Query("DELETE FROM game_queue")
    suspend fun clearQueue()

    /** The cache of another couple goes, queue and all, in one step (review M14 L7). */
    @Transaction
    suspend fun startOver(marker: GameDocumentEntity) {
        clearDocuments()
        clearQueue()
        put(marker)
    }

    /** Writes only while [stillCurrent] holds: a fetch that ran during sign-out must not come back (review H2). */
    @Transaction
    suspend fun putIf(
        stillCurrent: () -> Boolean,
        document: GameDocumentEntity,
    ): Boolean {
        if (!stillCurrent()) return false
        put(document)
        return true
    }

    @Query("SELECT * FROM game_queue WHERE roundId = :roundId ORDER BY id")
    fun observeQueue(roundId: String): Flow<List<GameQueueEntity>>

    @Query("SELECT * FROM game_queue ORDER BY id LIMIT 1")
    suspend fun nextInQueue(): GameQueueEntity?

    /** The oldest waiting row of a round that is not in [held]: one round's trouble does not stop the others. */
    @Query("SELECT * FROM game_queue WHERE roundId NOT IN (:held) ORDER BY id LIMIT 1")
    suspend fun nextInQueueExcept(held: List<String>): GameQueueEntity?

    @Insert
    suspend fun enqueue(row: GameQueueEntity)

    @Query("UPDATE game_queue SET attempts = attempts + 1 WHERE id = :id")
    suspend fun countAttempt(id: Long)

    @Query("DELETE FROM game_queue WHERE id = :id")
    suspend fun dequeue(id: Long)

    /** The answer arrived: it moves from the queue into the round in one step, so it never disappears in between. */
    @Transaction
    suspend fun confirm(
        id: Long,
        document: GameDocumentEntity?,
    ) {
        document?.let { put(it) }
        dequeue(id)
    }
}
