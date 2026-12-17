package com.hypergrapher.flove.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UserPreferencesTest {
    @get:Rule val folder = TemporaryFolder()

    private fun TestScope.prefs() =
        DataStoreUserPreferences(
            PreferenceDataStoreFactory.create(scope = backgroundScope + UnconfinedTestDispatcher(testScheduler)) {
                folder.newFile("test.preferences_pb").also { it.delete() }
            },
        )

    @Test
    fun defaults() =
        runTest {
            val p = prefs()
            assertEquals(0, p.lastSeenVersionCode.first())
            assertFalse(p.introSeen.first())
        }

    @Test
    fun pendingInviteCodeIsStoredAndClearedWithUserData() =
        runTest {
            val p = prefs()
            assertEquals(null, p.pendingInviteCode.first())
            p.setPendingInviteCode("ABC234")
            assertEquals("ABC234", p.pendingInviteCode.first())
            p.clearUserData()
            assertEquals(null, p.pendingInviteCode.first())
        }

    @Test
    fun clearUserDataKeepsDeviceFlags() =
        runTest {
            val p = prefs()
            p.setLastSeenVersionCode(7)
            p.setIntroSeen(true)
            p.clearUserData()
            assertEquals(0, p.lastSeenVersionCode.first())
            assertTrue(p.introSeen.first())
        }
}
