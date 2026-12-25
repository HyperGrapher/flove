package com.hypergrapher.flove.core.database

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.hypergrapher.flove.core.model.music.HumSound
import com.hypergrapher.flove.core.model.music.MomentSong
import com.hypergrapher.flove.core.model.music.MomentSource
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyVersion
import com.hypergrapher.flove.core.model.music.Track
import java.time.LocalDate

/**
 * M21A: a song we shared, cached from `song_list` (docs/design/02-backend.md 4.13). The server is the truth; a refresh
 * replaces the whole list. [trackKey] is `service:id`, like in [MusicTrackEntity].
 */
@Entity(tableName = "songs", indices = [Index("trackKey")])
data class SongEntity(
    @PrimaryKey val id: String,
    val trackKey: String,
    val sharedBy: String,
    val ownTitle: String?,
    val ownArtist: String?,
    val note: String?,
    /** The couple day it is a pick of, `yyyy-MM-dd`, or null. */
    val day: String?,
    /** Epoch microseconds, like the feed. */
    val createdAt: Long,
    /** M21C: my closed letter it waits in. */
    val letterId: String? = null,
    /** M21D: the recording of a kept hum. */
    @Embedded(prefix = "hum_") val hum: HumColumns? = null,
)

data class HumColumns(
    val path: String,
    val durationMs: Int,
    /** The bars, separated by commas. */
    val peaks: String,
)

@Entity(tableName = "song_reactions", primaryKeys = ["songId", "userId"])
data class SongReactionEntity(
    val songId: String,
    val userId: String,
    val reaction: String,
)

/** What a service said about a song: name, artist, the address of its cover. */
@Entity(tableName = "music_tracks")
data class MusicTrackEntity(
    @PrimaryKey val trackKey: String,
    val title: String,
    val artist: String?,
    val coverUrl: String?,
    val coverWidth: Int?,
    val coverHeight: Int?,
    val durationMs: Long?,
    val fetchedAt: Long,
    /** M21C: the same song at Spotify, for a song of YouTube Music. */
    @Embedded(prefix = "spotify_") val spotify: SpotifyVersionColumns? = null,
    val matchedAt: Long? = null,
)

data class SpotifyVersionColumns(
    val id: String,
    val sure: Boolean,
    val title: String,
    val artist: String?,
    val coverUrl: String?,
    val durationMs: Long?,
)

/** Each person's Song of the moment; one row a person, no history. */
@Entity(tableName = "moment_songs")
data class MomentSongEntity(
    @PrimaryKey val userId: String,
    val trackKey: String,
    val ownTitle: String?,
    val ownArtist: String?,
    val note: String?,
    val source: String,
    val setAt: Long,
    val kept: Boolean,
)

data class SongWithParts(
    @Embedded val song: SongEntity,
    @Relation(parentColumn = "trackKey", entityColumn = "trackKey")
    val track: MusicTrackEntity?,
    @Relation(parentColumn = "id", entityColumn = "songId")
    val reactions: List<SongReactionEntity>,
)

data class MomentWithTrack(
    @Embedded val moment: MomentSongEntity,
    @Relation(parentColumn = "trackKey", entityColumn = "trackKey")
    val track: MusicTrackEntity?,
)

private val SongRef.key: String get() = "${service.key}:$id"

/** Null for a service this version doesn't know, so a newer app on the other phone breaks nothing here. */
private fun refOf(key: String): SongRef? =
    SongService.of(key.substringBefore(':'))?.let { SongRef(it, key.substringAfter(':')) }

fun Song.toEntity() =
    SongEntity(
        id,
        ref.key,
        sharedBy,
        ownTitle,
        ownArtist,
        note,
        day?.toString(),
        createdAt.toEpochMicros(),
        letterId,
        hum?.toColumns(),
    )

private fun HumSound.toColumns() = HumColumns(path, durationMs, peaks.joinToString(","))

private fun HumColumns.toModel() = HumSound(path, durationMs, peaks.split(',').mapNotNull(String::toIntOrNull))

fun Song.reactionEntities() = reactions.map { (user, reaction) -> SongReactionEntity(id, user, reaction.key) }

fun MomentSong.toEntity() =
    MomentSongEntity(userId, ref.key, ownTitle, ownArtist, note, source.key, setAt.toEpochMicros(), kept)

fun Track.toEntity(ref: SongRef) =
    MusicTrackEntity(
        ref.key,
        title,
        artist,
        coverUrl,
        coverWidth,
        coverHeight,
        durationMs,
        fetchedAt.toEpochMicros(),
        spotify?.run { SpotifyVersionColumns(id, sure, title, artist, coverUrl, durationMs) },
        matchedAt?.toEpochMicros(),
    )

private fun MusicTrackEntity.toModel() =
    Track(
        title,
        artist,
        coverUrl,
        coverWidth,
        coverHeight,
        durationMs,
        instantOfEpochMicros(fetchedAt),
        spotify?.run { SpotifyVersion(id, sure, title, artist, coverUrl, durationMs) },
        matchedAt?.let(::instantOfEpochMicros),
    )

fun SongWithParts.toModel(): Song? =
    refOf(song.trackKey)?.let { ref ->
        Song(
            id = song.id,
            sharedBy = song.sharedBy,
            ref = ref,
            ownTitle = song.ownTitle,
            ownArtist = song.ownArtist,
            note = song.note,
            day = song.day?.let(LocalDate::parse),
            createdAt = instantOfEpochMicros(song.createdAt),
            track = track?.toModel(),
            reactions =
                reactions
                    .mapNotNull { row -> SongReaction.of(row.reaction)?.let { row.userId to it } }
                    .toMap(),
            letterId = song.letterId,
            hum = song.hum?.toModel(),
        )
    }

fun MomentWithTrack.toModel(): MomentSong? =
    refOf(moment.trackKey)?.let { ref ->
        MomentSong(
            userId = moment.userId,
            ref = ref,
            ownTitle = moment.ownTitle,
            ownArtist = moment.ownArtist,
            note = moment.note,
            source = MomentSource.of(moment.source),
            setAt = instantOfEpochMicros(moment.setAt),
            track = track?.toModel(),
            kept = moment.kept,
        )
    }
