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

/**
 * Room is the screens' source of truth (docs/design/01-architecture.md §4.1). Every schema change needs a
 * migration; destructive fallback is never allowed (it would silently wipe the local cache of a live app).
 */
@Database(
    entities = [ProfileEntity::class, CoupleEntity::class, FeedEventEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class FloveDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao

    abstract fun coupleDao(): CoupleDao

    abstract fun feedEventDao(): FeedEventDao

    /** Deletes every row (sign-out). `clearAllTables` must not run on the main thread. */
    suspend fun wipe() = withContext(Dispatchers.IO) { clearAllTables() }

    companion object {
        const val NAME = "flove.db"

        /** Add each new migration here, in order. */
        val MIGRATIONS = arrayOf(MIGRATION_1_2)
    }
}

@Module
@InstallIn(SingletonComponent::class)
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
}
