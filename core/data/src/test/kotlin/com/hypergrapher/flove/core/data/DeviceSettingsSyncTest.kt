package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.testing.FakeDeviceSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** Review H1: the phone's language and time zone reach the server. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeviceSettingsSyncTest {
    private fun DataTestEnv.sync(device: FakeDeviceSettings) =
        DeviceSettingsSync(session, db.profileDao(), profileSource, device)

    @Test
    fun aGermanPhoneInIstanbulTellsTheServerOnce() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.profiles.refreshMe() // the profile still has the defaults en / UTC
            val sync = env.sync(FakeDeviceSettings("de", "Europe/Istanbul"))

            assertEquals(Outcome.Success(true), sync.sync())
            assertEquals(listOf("de" to "Europe/Istanbul"), env.profileSource.localeCalls)
            val mine =
                env.db
                    .profileDao()
                    .observe("me")
                    .first()
            assertEquals("de", mine?.locale)
            assertEquals("Europe/Istanbul", mine?.timezone)

            assertEquals("nothing changed, nothing sent", Outcome.Success(false), sync.sync())
            assertEquals(1, env.profileSource.localeCalls.size)
        }

    @Test
    fun aChangedTimeZoneIsSentAgain() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.profiles.refreshMe()
            val device = FakeDeviceSettings("en", "UTC")
            val sync = env.sync(device)
            assertEquals(Outcome.Success(false), sync.sync())

            device.timezoneId = "Europe/Berlin" // the person travels
            assertEquals(Outcome.Success(true), sync.sync())
            assertEquals(listOf("en" to "Europe/Berlin"), env.profileSource.localeCalls)
        }

    @Test
    fun withoutACachedProfileNothingIsSent() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            assertEquals(Outcome.Success(false), env.sync(FakeDeviceSettings("de", "Europe/Berlin")).sync())
            assertTrue(env.profileSource.localeCalls.isEmpty())
        }

    @Test
    fun aFailedCallLeavesTheCacheAloneAndIsRetriedNextTime() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.profiles.refreshMe()
            val sync = env.sync(FakeDeviceSettings("de", "Europe/Berlin"))
            env.profileSource.error = IOException("offline")
            assertTrue(sync.sync() is Outcome.Failure)
            assertEquals(
                "en",
                env.db
                    .profileDao()
                    .observe("me")
                    .first()
                    ?.locale,
            )

            env.profileSource.error = null
            assertEquals(Outcome.Success(true), sync.sync())
        }

    @Test
    fun signUpSendsTheAppLanguage() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope, signedIn = false)
            AuthRepository(
                env.auth,
                env.session,
                FakeDeviceSettings("de"),
                env.preferences,
                this,
            ).signUp("ada@example.com", "secret-pass")
            assertEquals(listOf("signUp:ada@example.com:de"), env.auth.calls)
        }
}
