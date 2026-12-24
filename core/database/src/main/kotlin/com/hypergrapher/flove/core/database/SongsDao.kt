package com.hypergrapher.flove.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** M21A: our songs and the two Songs of the moment. Writes come from a full refresh, never from single rows. */
@Dao
@Suppress("TooManyFunctions") // one table family
interface SongsDao {
    @Transaction
    @Query("SELECT * FROM songs ORDER BY createdAt DESC")
    fun observeSongs(): Flow<List<SongWithParts>>

    @Transaction
    @Query("SELECT * FROM moment_songs")
    fun observeMoments(): Flow<List<MomentWithTrack>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSongs(rows: List<SongEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReactions(rows: List<SongReactionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTracks(rows: List<MusicTrackEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMoments(rows: List<MomentSongEntity>)

    @Query("DELETE FROM songs")
    suspend fun deleteSongs()

    @Query("DELETE FROM song_reactions")
    suspend fun deleteReactions()

    @Query("DELETE FROM music_tracks")
    suspend fun deleteTracks()

    @Query("DELETE FROM moment_songs")
    suspend fun deleteMoments()

    /**
     * Replaces everything with the server's answer, but only while [stillCurrent] is true inside the transaction: a
     * refresh that was running at sign-out must not write the previous couple's songs back. Returns whether it wrote.
     */
    @Transaction
    suspend fun replaceAllIf(
        stillCurrent: () -> Boolean,
        songs: List<SongEntity>,
        reactions: List<SongReactionEntity>,
        moments: List<MomentSongEntity>,
        tracks: List<MusicTrackEntity>,
    ): Boolean {
        if (!stillCurrent()) return false
        deleteSongs()
        deleteReactions()
        deleteMoments()
        deleteTracks()
        insertTracks(tracks)
        insertSongs(songs)
        insertReactions(reactions)
        insertMoments(moments)
        return true
    }
}
