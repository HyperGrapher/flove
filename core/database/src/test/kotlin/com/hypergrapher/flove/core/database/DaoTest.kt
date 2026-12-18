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
                    .observeAll()
                    .first()
                    .currentFor("u1")
                    ?.toSnapshot(),
            )
            // H2: the partner's own phone session must never see this row as its couple
            assertNull(
                db
                    .coupleDao()
                    .observeAll()
                    .first()
                    .currentFor("u2"),
            )
            // M8: replace leaves exactly one couple behind
            db.coupleDao().replace(snapshot.toEntity().copy(id = "c2"))
            assertEquals(
                listOf("c2"),
                db
                    .coupleDao()
                    .observeAll()
                    .first()
                    .map { it.id },
            )
            db.coupleDao().clear()
            assertNull(
                db
                    .coupleDao()
                    .observeAll()
                    .first()
                    .currentFor("u1"),
            )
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

    private fun feedEvent(
        id: String,
        at: Long,
        silent: Boolean = false,
        subject: String? = null,
    ) = FeedEvent(
        id,
        "c1",
        "u1",
        "question_answered",
        "question",
        subject,
        LocalDate.of(2026, 12, 16),
        "{}",
        silent,
        Instant.ofEpochSecond(at),
    ).toEntity()

    // Review M08 H1
    @Test
    fun silentEventsAreNotInTheFeedQueries() =
        runTest {
            db.feedEventDao().upsertAll(listOf(feedEvent("a", 1), feedEvent("quiet", 2, silent = true)))
            assertEquals(
                listOf("a"),
                db
                    .feedEventDao()
                    .observeRecent("c1", 10)
                    .first()
                    .map { it.id },
            )
        }

    // Review M08 M8: only the read marks of events in the window are loaded
    @Test
    fun readIdsAreLimitedToTheEventsInTheWindow() =
        runTest {
            db.feedEventDao().upsertAll(listOf(feedEvent("old", 1), feedEvent("new", 3), feedEvent("mid", 2)))
            db.feedStateDao().markRead(
                listOf(FeedReadEntity("old", 1), FeedReadEntity("new", 1), FeedReadEntity("gone", 1)),
            )
            assertEquals(listOf("new"), db.feedStateDao().observeReadIds("c1", 2).first())
        }

    // Review M08 M6
    @Test
    fun unsentMarksAreListedUntilTheyAreSynced() =
        runTest {
            db.feedStateDao().markRead(listOf(FeedReadEntity("a", 1), FeedReadEntity("b", 2)))
            assertEquals(listOf("a", "b"), db.feedStateDao().unsynced(10))
            assertEquals(listOf("a"), db.feedStateDao().unsynced(1))
            db.feedStateDao().setSynced(listOf("a"))
            assertEquals(listOf("b"), db.feedStateDao().unsynced(10))
        }

    // Review M08 H2 and M3: the item's own flag and my answers both close an item; the prompt comes with it
    @Test
    fun feedItemInfoSaysWhichItemsStillWaitForMe() =
        runTest {
            db.feedEventDao().upsertAll(listOf(feedEvent("e1", 1, subject = "i1"), feedEvent("e2", 2, subject = "i2")))

            fun item(
                id: String,
                mine: Boolean,
            ) = DailyItemEntity(id, "s1", 1, "q-$id", "k", "yes_no", "Prompt $id", "", mine, false)
            db.questionsDao().upsertItems(listOf(item("i1", mine = false), item("i2", mine = true)))
            val info =
                db
                    .feedStateDao()
                    .observeItemInfo("u1", "c1", 10)
                    .first()
                    .associateBy { it.itemId }
            assertEquals(true, info.getValue("i1").open)
            assertEquals(false, info.getValue("i2").open)
            assertEquals("Prompt i1", info.getValue("i1").prompt)
        }

    @Test
    fun clearAllTablesWipesTheCache() =
        runTest {
            db.profileDao().upsert(Profile(id = "u1", displayName = "Ada").toEntity())
            db.clearAllTables()
            assertNull(db.profileDao().observe("u1").first())
        }
}
