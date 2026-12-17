package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.NotificationPrefs
import com.hypergrapher.flove.core.testing.FakePushDataSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class PushRepositoryTest {
    private val source = FakePushDataSource()
    private val repository = PushRepository(source)

    @Test
    fun `a registered token is stored with its device label`() =
        runTest {
            assertTrue(repository.registerToken("token-1", "Pixel") is Outcome.Success)
            assertEquals(mapOf("token-1" to "Pixel"), source.registered)
        }

    @Test
    fun `unregistering removes the token`() =
        runTest {
            repository.registerToken("token-1", "Pixel")
            repository.unregisterToken("token-1")
            assertTrue(source.registered.isEmpty())
        }

    @Test
    fun `a failed call is an outcome, not a crash`() =
        runTest {
            source.nextError = IOException("offline")
            assertTrue(repository.registerToken("token-1", "Pixel") is Outcome.Failure)
            assertTrue(source.registered.isEmpty())
        }

    @Test
    fun `preferences are saved and read back`() =
        runTest {
            val prefs = NotificationPrefs(types = mapOf("thread_message" to false), quietStart = 1320, quietEnd = 420)
            assertTrue(repository.savePrefs(prefs) is Outcome.Success)
            assertEquals(prefs, (repository.prefs() as Outcome.Success).value)
        }

    @Test
    fun `the test push reports how many devices are registered`() =
        runTest {
            source.devices = 2
            assertEquals(2, (repository.sendTestPush() as Outcome.Success).value)
        }
}
