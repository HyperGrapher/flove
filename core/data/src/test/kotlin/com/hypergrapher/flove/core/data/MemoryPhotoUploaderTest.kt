package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.memories.smallPhotoPath
import com.hypergrapher.flove.core.network.FloveServerException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/** M11: the photos of a memory go to the bucket once each and are registered, whatever the connection does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MemoryPhotoUploaderTest {
    @get:Rule val folder = TemporaryFolder()

    /** Every staged file is "a picture" except one whose content says it is not. */
    private class FakeEncoder : PhotoEncoder {
        override fun encode(file: File): EncodedPhoto? =
            when (file.readText()) {
                "not a picture" -> null
                "explodes" -> throw OutOfMemoryError("bitmap too large")
                else -> EncodedPhoto(file.readBytes(), 1200, 800, "small ${file.name}".toByteArray())
            }
    }

    private fun stage(
        dir: File,
        name: String,
        content: String = "picture $name",
    ) = File(dir, "$name.$STAGED_EXTENSION").apply { writeText(content) }

    private fun uploader(env: DataTestEnv) =
        MemoryPhotoUploader(FakeEncoder(), env.storageSource, env.memoriesSource, env.memories)

    @Test
    fun everyStagedPhotoIsUploadedOnceAndRegisteredThenItsFilesAreGone() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val memory = (env.memories.create("Five photos", null, null, null) as Outcome.Success).value
            val dir =
                folder.newFolder("upload").also {
                    stage(it, "001")
                    stage(it, "002")
                }

            val progress = mutableListOf<Pair<Int, Int>>()
            val outcome = uploader(env).run(dir, memory, "couple1") { done, total -> progress += done to total }

            assertTrue(outcome is Outcome.Success)
            assertEquals("two photos, each with its small file", 4, env.storageSource.uploaded.size)
            assertTrue(
                env.storageSource.uploaded.keys
                    .all { it.startsWith("couple1/memories/$memory/") },
            )
            assertEquals(
                2,
                env.memories.memories
                    .first()
                    .single()
                    .photos.size,
            )
            assertEquals(listOf(0 to 2, 1 to 2, 2 to 2), progress)
            assertFalse(dir.exists())
        }

    @Test
    fun aFailedAttemptIsResumedWithoutUploadingAnyPhotoTwice() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val memory = (env.memories.create("Offline", null, null, null) as Outcome.Success).value
            val dir =
                folder.newFolder("resume").also {
                    stage(it, "001")
                    stage(it, "002")
                }
            val work = uploader(env)

            env.storageSource.uploadError = IOException("offline")
            val first = work.run(dir, memory, "couple1") { _, _ -> }
            assertEquals(Outcome.Failure(FloveError.Network), first)
            assertTrue(dir.exists())

            env.storageSource.uploadError = null
            val second = work.run(dir, memory, "couple1") { _, _ -> }

            assertTrue(second is Outcome.Success)
            assertEquals("two photos, each with its small file", 4, env.storageSource.uploaded.size)
            assertEquals(
                2,
                env.memories.memories
                    .first()
                    .single()
                    .photos.size,
            )
        }

    /** Review M1: the file is on the server, the phone never heard so; the retry must not be refused. */
    @Test
    fun aPhotoWhoseAnswerWasLostIsUploadedAgain() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val memory = (env.memories.create("Lost", null, null, null) as Outcome.Success).value
            val dir = folder.newFolder("lost").also { stage(it, "001") }
            val work = uploader(env)

            env.storageSource.loseNextAnswer = true
            assertEquals(Outcome.Failure(FloveError.Network), work.run(dir, memory, "couple1") { _, _ -> })
            assertTrue(work.run(dir, memory, "couple1") { _, _ -> } is Outcome.Success)
            assertEquals(2, env.storageSource.uploaded.size)
        }

    @Test
    fun aRegistrationThatFailsAfterTheUploadIsRetriedWithTheSamePath() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val memory = (env.memories.create("Registration", null, null, null) as Outcome.Success).value
            val dir = folder.newFolder("register").also { stage(it, "001") }
            val work = uploader(env)

            env.memoriesSource.error = IOException("offline")
            assertEquals(Outcome.Failure(FloveError.Network), work.run(dir, memory, "couple1") { _, _ -> })
            val uploadedPath =
                env.storageSource.uploaded.keys
                    .single { !it.endsWith("_s.webp") }

            env.memoriesSource.error = null
            assertTrue(work.run(dir, memory, "couple1") { _, _ -> } is Outcome.Success)
            assertEquals(setOf(uploadedPath, smallPhotoPath(uploadedPath)), env.storageSource.uploaded.keys)
            assertEquals(
                uploadedPath,
                env.memories.memories
                    .first()
                    .single()
                    .photos
                    .single()
                    .path,
            )
        }

    @Test
    fun aPhotoTheServerNeverTakesIsDroppedWithItsFile() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val memory = (env.memories.create("Gone", null, null, null) as Outcome.Success).value
            val dir = folder.newFolder("refused").also { stage(it, "001") }
            env.memoriesSource.memories.clear()
            env.memoriesSource.error = FloveServerException("NOT_FOUND")

            val outcome = uploader(env).run(dir, memory, "couple1") { _, _ -> }

            assertTrue(outcome is Outcome.Success)
            assertEquals("the photo and its small file", 2, env.storageSource.deleted.size)
            assertFalse(dir.exists())
        }

    @Test
    fun aFileThatIsNotAPictureIsSkipped() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val memory = (env.memories.create("Mixed", null, null, null) as Outcome.Success).value
            val dir =
                folder.newFolder("mixed").also {
                    stage(it, "001", content = "not a picture")
                    stage(it, "002")
                }

            assertTrue(uploader(env).run(dir, memory, "couple1") { _, _ -> } is Outcome.Success)
            assertEquals("one photo and its small file", 2, env.storageSource.uploaded.size)
            assertFalse(dir.exists())
        }

    // M5: a photo has a small version next to it; both go up before the photo is registered, both are deleted together.
    @Test
    fun aRunUploadsTheFullAndTheSmallFileOnceAndRegistersTheFullPath() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val memory = (env.memories.create("Small and large", null, null, null) as Outcome.Success).value
            val dir = folder.newFolder("both").also { stage(it, "001") }

            val outcome = uploader(env).run(dir, memory, "couple1") { _, _ -> }

            assertTrue(outcome is Outcome.Success)
            val paths =
                env.storageSource.uploaded.keys
                    .toList()
            assertEquals(2, paths.size)
            val full = paths.single { !it.endsWith("_s.webp") }
            assertTrue(paths.contains(smallPhotoPath(full)))
            val photo =
                env.memories.memories
                    .first()
                    .single()
                    .photos
                    .single()
            assertEquals(full, photo.path)
            assertEquals(smallPhotoPath(full), photo.smallPath)
        }

    @Test
    fun anEncoderThatBlowsUpDropsOnlyThatPhoto() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val memory = (env.memories.create("Heavy", null, null, null) as Outcome.Success).value
            val dir =
                folder.newFolder("boom").also {
                    stage(it, "001", content = "explodes")
                    stage(it, "002")
                }

            val outcome = uploader(env).run(dir, memory, "couple1") { _, _ -> }

            assertTrue(outcome is Outcome.Success)
            assertEquals(
                "only the second photo arrived",
                1,
                env.memories.memories
                    .first()
                    .single()
                    .photos.size,
            )
        }

    @Test
    fun aPhotoOverTheLimitIsDroppedAndCounted() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val memory = (env.memories.create("Full", null, null, null) as Outcome.Success).value
            env.memoriesSource.addPhotoError = FloveServerException("LIMIT_REACHED:photos")
            val dir = folder.newFolder("limit").also { stage(it, "001") }

            val outcome = uploader(env).run(dir, memory, "couple1") { _, _ -> }

            assertEquals(1, (outcome as Outcome.Success).value)
            assertTrue(
                "both files of the refused photo are removed from the bucket",
                env.storageSource.uploaded.isEmpty(),
            )
        }
}
