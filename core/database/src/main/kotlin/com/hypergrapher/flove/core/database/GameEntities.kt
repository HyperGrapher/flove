package com.hypergrapher.flove.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * M14: what the game functions returned, as JSON: the Explore state under `explore`, a round under `round:<id>`. Nested
 * results that are always read and replaced whole need no tables of their own.
 */
@Entity(tableName = "game_documents")
data class GameDocumentEntity(
    @PrimaryKey val key: String,
    val json: String,
    /** When it was last written; old rounds leave the cache by this (review M14 L7). */
    @ColumnInfo(defaultValue = "0") val writtenAt: Long = 0,
)

/** M14: my answers on their way to the server, sent oldest first. They survive the app being closed. */
@Entity(tableName = "game_queue")
data class GameQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val roundId: String,
    /** `answer`, `pass` or `finish`. */
    val action: String,
    val promptId: String?,
    val role: String?,
    val value: String?,
    val attempts: Int = 0,
)
