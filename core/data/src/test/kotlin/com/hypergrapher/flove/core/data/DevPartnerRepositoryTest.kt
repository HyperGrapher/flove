package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.memories.smallPhotoPath
import com.hypergrapher.flove.core.testing.FakeDevPartnerDataSource
import com.hypergrapher.flove.core.testing.FakeTune
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DevPartnerRepositoryTest {
    private fun TestScope.env() = DataTestEnv(backgroundScope)

    private fun DataTestEnv.devPartner(source: FakeDevPartnerDataSource) =
        DevPartnerRepository(session, couples, profiles, source, storageSource, FakeTune)

    @Test
    fun addMemoryCreatesItUploadsTheSamplePhotoIntoItsFolderAndAttachesIt() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val source =
                FakeDevPartnerDataSource().apply {
                    exists = true
                    paired = true
                }
            env.coupleSource.snapshot = COUPLE
            env.couples.refresh()
            val coupleId = env.couples.coupleId.first()!!

            val outcome = env.devPartner(source).addMemory()

            assertTrue(outcome is Outcome.Success)
            assertEquals(listOf("act:add_memory", "act:add_memory_photo"), source.calls)
            // the photo and its small version (review M11 M5)
            assertEquals(2, env.storageSource.uploaded.size)
            val path =
                env.storageSource.uploaded.keys
                    .single { !it.endsWith("_s.webp") }
            assertTrue(env.storageSource.uploaded.containsKey(smallPhotoPath(path)))
            assertTrue(path, path.startsWith("$coupleId/memories/bot-memory-1/"))
            assertTrue(path, path.endsWith(".webp"))
            val bytes = env.storageSource.uploaded.getValue(path)
            assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
            assertEquals("WEBP", String(bytes, 8, 4, Charsets.US_ASCII))
            assertEquals("bot-memory-1", (outcome as Outcome.Success).value.memoryId)
            env.close()
        }

    @Test
    fun aFailedUploadLeavesTheMemoryWithoutItsPhoto() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val source =
                FakeDevPartnerDataSource().apply {
                    exists = true
                    paired = true
                }
            env.storageSource.uploadError = IOException("offline")

            val outcome = env.devPartner(source).addMemory()

            assertTrue(outcome is Outcome.Failure)
            assertEquals(listOf("act:add_memory"), source.calls)
            env.close()
        }
}
