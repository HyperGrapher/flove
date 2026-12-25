package com.hypergrapher.flove.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.execSQL
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Singleton

/** M04: the start date lives on the profile until pairing. */
val MIGRATION_1_2 =
    object : androidx.room.migration.Migration(1, 2) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL("ALTER TABLE profiles ADD COLUMN togetherSince TEXT")
        }
    }

/** M05: daily questions, answers and thread messages. */
@Suppress("MaxLineLength") // the SQL is copied from the exported schema 3.json
val MIGRATION_2_3 =
    object : androidx.room.migration.Migration(2, 3) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `daily_sets` (`id` TEXT NOT NULL, `day` TEXT NOT NULL, `nextDayStart` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `daily_items` (`itemId` TEXT NOT NULL, `setId` TEXT NOT NULL, `position` INTEGER NOT NULL, `questionId` TEXT NOT NULL, `key` TEXT NOT NULL, `kind` TEXT NOT NULL, `prompt` TEXT NOT NULL, `options` TEXT NOT NULL, `mine` INTEGER NOT NULL, `theirs` INTEGER NOT NULL, PRIMARY KEY(`itemId`))",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_daily_items_setId_position` ON `daily_items` (`setId`, `position`)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `answers` (`id` TEXT NOT NULL, `setId` TEXT NOT NULL, `questionId` TEXT NOT NULL, `userId` TEXT NOT NULL, `choice` INTEGER, `text` TEXT, PRIMARY KEY(`id`))",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_answers_setId_questionId` ON `answers` (`setId`, `questionId`)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `thread_messages` (`id` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `authorId` TEXT NOT NULL, `body` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_thread_messages_subjectId_createdAt` ON `thread_messages` (`subjectId`, `createdAt`)",
            )
        }
    }

/** Review M08 M6: read marks remember whether the server has them, so a failed call is retried. */
val MIGRATION_5_6 =
    object : androidx.room.migration.Migration(5, 6) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL("ALTER TABLE `feed_reads` ADD COLUMN `synced` INTEGER NOT NULL DEFAULT 0")
        }
    }

/** M09: my day ratings, for "Needs you" on the partner's rating. */
val MIGRATION_6_7 =
    object : androidx.room.migration.Migration(6, 7) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `my_day_ratings` " +
                    "(`userId` TEXT NOT NULL, `day` TEXT NOT NULL, `rating` INTEGER NOT NULL, " +
                    "`line` TEXT, `mood` TEXT, PRIMARY KEY(`userId`, `day`))",
            )
        }
    }

/** M08: the partner feed's read marks. */
val MIGRATION_4_5 =
    object : androidx.room.migration.Migration(4, 5) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `feed_reads` " +
                    "(`eventId` TEXT NOT NULL, `readAt` INTEGER NOT NULL, PRIMARY KEY(`eventId`))",
            )
        }
    }

/**
 * Review M11: `feed_events.createdAt` now holds epoch microseconds (it was milliseconds), so paging by
 * (created_at, id) keeps the server's full precision. The feed is only a cache; the rows come back from the server.
 */
val MIGRATION_3_4 =
    object : androidx.room.migration.Migration(3, 4) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL("DELETE FROM feed_events")
        }
    }

/** M11: memories, their photos and each partner's side, cached from `list_memories` (docs/design/02-backend.md 4.7). */
@Suppress("MaxLineLength") // the SQL is copied from the exported schema 8.json
val MIGRATION_7_8 =
    object : androidx.room.migration.Migration(7, 8) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `memories` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `happenedOn` TEXT NOT NULL, `placeName` TEXT, `createdBy` TEXT NOT NULL, `coverPhotoId` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `memory_photos` (`id` TEXT NOT NULL, `memoryId` TEXT NOT NULL, `path` TEXT NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `position` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`memoryId`) REFERENCES `memories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_memory_photos_memoryId` ON `memory_photos` (`memoryId`)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `memory_sides` (`memoryId` TEXT NOT NULL, `userId` TEXT NOT NULL, `body` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`memoryId`, `userId`), FOREIGN KEY(`memoryId`) REFERENCES `memories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
        }
    }

/** M12: the cached letters (docs/design/02-backend.md 4.8). Text is never cached. */
val MIGRATION_8_9 =
    object : androidx.room.migration.Migration(8, 9) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `letters` (`id` TEXT NOT NULL, `fromUser` TEXT NOT NULL, " +
                    "`toUser` TEXT NOT NULL, `title` TEXT NOT NULL, `occasion` TEXT NOT NULL, " +
                    "`triggerKind` TEXT NOT NULL, `openAt` INTEGER, `triggerMoods` TEXT NOT NULL, " +
                    "`status` TEXT NOT NULL, `sealedAt` INTEGER, `deliveredAt` INTEGER, `openedAt` INTEGER, " +
                    "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
        }
    }

/** The Room schema version; the migration test upgrades to this one (review M09 L6). */
const val FLOVE_DB_VERSION = 18

/**
 * Room is the screens' source of truth (docs/design/01-architecture.md §4.1). Every schema change needs a
 * migration; destructive fallback is never allowed (it would silently wipe the local cache of a live app).
 */
val MIGRATION_9_10 =
    object : androidx.room.migration.Migration(9, 10) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `calendar_events` (`eventId` TEXT NOT NULL, `createdBy` TEXT, " +
                    "`who` TEXT NOT NULL, `startsAt` INTEGER NOT NULL, `myResponse` TEXT, PRIMARY KEY(`eventId`))",
            )
        }
    }

/** M14: the cached game state and the queue of answers (docs/design/13-explore-games.md §7.2). */
val MIGRATION_10_11 =
    object : androidx.room.migration.Migration(10, 11) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `game_documents` (`key` TEXT NOT NULL, `json` TEXT NOT NULL, " +
                    "PRIMARY KEY(`key`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `game_queue` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`roundId` TEXT NOT NULL, `action` TEXT NOT NULL, `promptId` TEXT, `role` TEXT, `value` TEXT, " +
                    "`attempts` INTEGER NOT NULL)",
            )
        }
    }

/** Review M14 L7: cached rounds know when they were written, so old ones can go. */
val MIGRATION_11_12 =
    object : androidx.room.migration.Migration(11, 12) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL("ALTER TABLE `game_documents` ADD COLUMN `writtenAt` INTEGER NOT NULL DEFAULT 0")
            // what is cached now counts as written today
            connection.execSQL(
                "UPDATE `game_documents` SET `writtenAt` = CAST(strftime('%s', 'now') AS INTEGER) * 1000",
            )
        }
    }

/** M17: a day start or time zone that takes effect tomorrow. */
val MIGRATION_12_13 =
    object : androidx.room.migration.Migration(12, 13) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL("ALTER TABLE `couples` ADD COLUMN `pendingDayStart` INTEGER")
            connection.execSQL("ALTER TABLE `couples` ADD COLUMN `pendingTimezone` TEXT")
            connection.execSQL("ALTER TABLE `couples` ADD COLUMN `pendingFrom` INTEGER")
            connection.execSQL("ALTER TABLE `couples` ADD COLUMN `pendingDay` TEXT")
        }
    }

/** M18: what the home-screen widgets read and no other table holds. */
val MIGRATION_13_14 =
    object : androidx.room.migration.Migration(13, 14) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `partner_feelings` (`ownerId` TEXT NOT NULL, `mood` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, PRIMARY KEY(`ownerId`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `next_together` (`ownerId` TEXT NOT NULL, `eventId` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL, `kind` TEXT NOT NULL, `allDay` INTEGER NOT NULL, " +
                    "`startsAt` INTEGER NOT NULL, `endsAt` INTEGER, PRIMARY KEY(`ownerId`))",
            )
        }
    }

/** M20: where a memory was. */
val MIGRATION_14_15 =
    object : androidx.room.migration.Migration(14, 15) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL("ALTER TABLE `memories` ADD COLUMN `lat` REAL")
            connection.execSQL("ALTER TABLE `memories` ADD COLUMN `lng` REAL")
        }
    }

/** M21A: our songs, their reactions, what the services say about them, and the two Songs of the moment. */
val MIGRATION_15_16 =
    object : androidx.room.migration.Migration(15, 16) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `songs` (`id` TEXT NOT NULL, `trackKey` TEXT NOT NULL, " +
                    "`sharedBy` TEXT NOT NULL, `ownTitle` TEXT, `ownArtist` TEXT, `note` TEXT, `day` TEXT, " +
                    "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_trackKey` ON `songs` (`trackKey`)")
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `song_reactions` (`songId` TEXT NOT NULL, `userId` TEXT NOT NULL, " +
                    "`reaction` TEXT NOT NULL, PRIMARY KEY(`songId`, `userId`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `music_tracks` (`trackKey` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                    "`artist` TEXT, `coverUrl` TEXT, `coverWidth` INTEGER, `coverHeight` INTEGER, " +
                    "`durationMs` INTEGER, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`trackKey`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `moment_songs` (`userId` TEXT NOT NULL, `trackKey` TEXT NOT NULL, " +
                    "`ownTitle` TEXT, `ownArtist` TEXT, `note` TEXT, `source` TEXT NOT NULL, " +
                    "`setAt` INTEGER NOT NULL, `kept` INTEGER NOT NULL, PRIMARY KEY(`userId`))",
            )
        }
    }

/** M21C: songs on memories and in letters, "Our song", and the Spotify version of a song of YouTube Music. */
val MIGRATION_16_17 =
    object : androidx.room.migration.Migration(16, 17) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            connection.execSQL("ALTER TABLE `memories` ADD COLUMN `songId` TEXT")
            connection.execSQL("ALTER TABLE `couples` ADD COLUMN `ourSongId` TEXT")
            connection.execSQL("ALTER TABLE `songs` ADD COLUMN `letterId` TEXT")
            listOf("id TEXT", "sure INTEGER", "title TEXT", "artist TEXT", "coverUrl TEXT", "durationMs INTEGER")
                .forEach { connection.execSQL("ALTER TABLE `music_tracks` ADD COLUMN spotify_$it") }
            connection.execSQL("ALTER TABLE `music_tracks` ADD COLUMN `matchedAt` INTEGER")
        }
    }

/** M21D: the recording of a kept hum. The rounds themselves are a document in `game_documents`. */
val MIGRATION_17_18 =
    object : androidx.room.migration.Migration(17, 18) {
        override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
            listOf("path TEXT", "durationMs INTEGER", "peaks TEXT")
                .forEach { connection.execSQL("ALTER TABLE `songs` ADD COLUMN hum_$it") }
        }
    }

@Database(
    entities = [
        ProfileEntity::class,
        CoupleEntity::class,
        FeedEventEntity::class,
        DailySetEntity::class,
        DailyItemEntity::class,
        AnswerEntity::class,
        ThreadMessageEntity::class,
        FeedReadEntity::class,
        MyDayRatingEntity::class,
        MemoryEntity::class,
        MemoryPhotoEntity::class,
        MemorySideEntity::class,
        LetterEntity::class,
        CalendarEventEntity::class,
        GameDocumentEntity::class,
        GameQueueEntity::class,
        PartnerFeelingEntity::class,
        NextTogetherEntity::class,
        SongEntity::class,
        SongReactionEntity::class,
        MusicTrackEntity::class,
        MomentSongEntity::class,
    ],
    version = FLOVE_DB_VERSION,
    exportSchema = true,
)
abstract class FloveDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao

    abstract fun coupleDao(): CoupleDao

    abstract fun feedEventDao(): FeedEventDao

    abstract fun feedStateDao(): FeedStateDao

    abstract fun questionsDao(): QuestionsDao

    abstract fun ritualsDao(): RitualsDao

    abstract fun memoriesDao(): MemoriesDao

    abstract fun lettersDao(): LettersDao

    abstract fun calendarDao(): CalendarDao

    abstract fun gamesDao(): GamesDao

    abstract fun widgetDao(): WidgetDao

    abstract fun songsDao(): SongsDao

    /** Deletes every row (sign-out). `clearAllTables` must not run on the main thread. */
    suspend fun wipe() = withContext(Dispatchers.IO) { clearAllTables() }

    companion object {
        const val NAME = "flove.db"

        /** Add each new migration here, in order. */
        val MIGRATIONS =
            arrayOf(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
                MIGRATION_10_11,
                MIGRATION_11_12,
                MIGRATION_12_13,
                MIGRATION_13_14,
                MIGRATION_14_15,
                MIGRATION_15_16,
                MIGRATION_16_17,
                MIGRATION_17_18,
            )
    }
}

@Module
@InstallIn(SingletonComponent::class)
@Suppress("TooManyFunctions") // one per DAO
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
    ): FloveDatabase =
        Room
            .databaseBuilder(context, FloveDatabase::class.java, FloveDatabase.NAME)
            .apply { FloveDatabase.MIGRATIONS.forEach { addMigrations(it) } }
            .build()

    @Provides
    fun provideProfileDao(db: FloveDatabase): ProfileDao = db.profileDao()

    @Provides
    fun provideCoupleDao(db: FloveDatabase): CoupleDao = db.coupleDao()

    @Provides
    fun provideFeedEventDao(db: FloveDatabase): FeedEventDao = db.feedEventDao()

    @Provides
    fun provideQuestionsDao(db: FloveDatabase): QuestionsDao = db.questionsDao()

    @Provides
    fun provideFeedStateDao(db: FloveDatabase): FeedStateDao = db.feedStateDao()

    @Provides
    fun provideRitualsDao(db: FloveDatabase): RitualsDao = db.ritualsDao()

    @Provides
    fun provideMemoriesDao(db: FloveDatabase): MemoriesDao = db.memoriesDao()

    @Provides
    fun provideLettersDao(db: FloveDatabase): LettersDao = db.lettersDao()

    @Provides
    fun provideCalendarDao(db: FloveDatabase): CalendarDao = db.calendarDao()

    @Provides
    fun provideGamesDao(db: FloveDatabase): GamesDao = db.gamesDao()

    @Provides
    fun provideWidgetDao(db: FloveDatabase): WidgetDao = db.widgetDao()

    @Provides
    fun provideSongsDao(db: FloveDatabase): SongsDao = db.songsDao()
}
