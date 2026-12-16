package com.hypergrapher.flove.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.Couple
import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.Profile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DaoTest {
    private lateinit var db: FloveDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, FloveDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun profileRoundTrips() =
        runTest {
            val profile =
                Profile(
                    id = "u1",
                    displayName = "Ada",
                    birthday = LocalDate.of(1995, 2, 28),
                    isTester = true,
                    lastActiveAt = Instant.ofEpochSecond(100),
                )
            db.profileDao().upsert(profile.toEntity())
            assertEquals(
                profile,
                db
                    .profileDao()
                    .observe("u1")
                    .first()
                    ?.toModel(),
            )
            assertNull(db.profileDao().observe("missing").first())
        }

    @Test
    fun profileUpsertReplaces() =
        runTest {
            db.profileDao().upsert(Profile(id = "u1", displayName = "Ada").toEntity())
            db.profileDao().upsert(Profile(id = "u1", displayName = "Ada L").toEntity())
            assertEquals(
                "Ada L",
                db
                    .profileDao()
                    .observe("u1")
                    .first()
                    ?.displayName,
            )
        }

    @Test
    fun coupleSnapshotRoundTripsAndClears() =
        runTest {
            val snapshot =
                CoupleSnapshot(
                    Couple(
                        "c1",
                        "Europe/Berlin",
                        120,
                        LocalDate.of(2024, 5, 1),
                        true,
                        PremiumSource.Play,
                        Instant.ofEpochSecond(2_000_000_000),
                    ),
                    partnerId = "u2",
                )
            db.coupleDao().upsert(snapshot.toEntity())
            assertEquals(
                snapshot,
                db
                    .coupleDao()
                    .observeCurrent()
                    .first()
                    ?.toSnapshot(),
            )
            db.coupleDao().clear()
            assertNull(db.coupleDao().observeCurrent().first())
        }

    @Test
    fun feedEventsAreNewestFirstAndLimited() =
        runTest {
            fun event(
                id: String,
                at: Long,
            ) = FeedEvent(
                id,
                "c1",
                "u1",
                "paired",
                null,
                null,
                LocalDate.of(2026, 12, 16),
                "{}",
                false,
                Instant.ofEpochSecond(at),
            )
            db.feedEventDao().upsertAll(listOf(event("a", 1), event("b", 3), event("c", 2)).map { it.toEntity() })
            assertEquals(
                listOf("b", "c"),
                db
                    .feedEventDao()
                    .observeRecent("c1", 2)
                    .first()
                    .map { it.id },
            )
            assertEquals(emptyList<FeedEventEntity>(), db.feedEventDao().observeRecent("other", 10).first())
        }

    @Test
    fun clearAllTablesWipesTheCache() =
        runTest {
            db.profileDao().upsert(Profile(id = "u1", displayName = "Ada").toEntity())
            db.clearAllTables()
            assertNull(db.profileDao().observe("u1").first())
        }
}
