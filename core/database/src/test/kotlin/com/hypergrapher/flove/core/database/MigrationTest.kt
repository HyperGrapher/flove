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
        helper.runMigrationsAndValidate("migration-test", 4, true, *FloveDatabase.MIGRATIONS).close()
    }
}
