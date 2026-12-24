package com.hypergrapher.flove.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Review L15: every Room upgrade is run against the exported schema, so a missing migration fails CI. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            FloveDatabase::class.java,
        )

    @Test
    fun everyVersionUpgradesToTheLatest() {
        helper.createDatabase("migration-test", 1).close()
        helper.runMigrationsAndValidate("migration-test", FLOVE_DB_VERSION, true, *FloveDatabase.MIGRATIONS).close()
    }

    /** Review M08 M6: marks written before the upgrade are unsent, so they go to the server with the next call. */
    @Test
    fun readMarksOfVersion5AreUnsyncedAfterTheUpgrade() {
        helper.createDatabase("migration-test-5", 5).apply {
            execSQL("INSERT INTO feed_reads (eventId, readAt) VALUES ('e1', 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate("migration-test-5", 6, true, *FloveDatabase.MIGRATIONS)
        db.query("SELECT synced FROM feed_reads WHERE eventId = 'e1'").use {
            it.moveToFirst()
            org.junit.Assert.assertEquals(0, it.getInt(0))
        }
        db.close()
    }

    /** M18 made version 14 and M20 version 15: a phone at 13 gets both, and its memories stay, without a spot. */
    @Test
    fun version13GetsTheWidgetTablesAndTheSpotOfAMemory() {
        helper.createDatabase("migration-test-13", 13).apply {
            execSQL(
                "INSERT INTO memories (id, title, happenedOn, createdBy, createdAt, updatedAt) " +
                    "VALUES ('m1', 'Lake', '2026-07-01', 'u1', 1, 1)",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate("migration-test-13", 15, true, *FloveDatabase.MIGRATIONS)
        db.query("SELECT title, lat, lng FROM memories").use {
            it.moveToFirst()
            org.junit.Assert.assertEquals("Lake", it.getString(0))
            org.junit.Assert.assertTrue(it.isNull(1) && it.isNull(2))
        }
        db.query("SELECT (SELECT COUNT(*) FROM partner_feelings) + (SELECT COUNT(*) FROM next_together)").use {
            it.moveToFirst()
            org.junit.Assert.assertEquals(0, it.getInt(0))
        }
        db.close()
    }
}
