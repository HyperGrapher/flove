package com.hypergrapher.flove.core.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.FloveLog
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.SessionState
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

class AvatarGeometryTest {
    @Test
    fun sampleSizeKeepsTheShortSideAtOrAboveTheTarget() {
        assertEquals(1, AvatarGeometry.sampleSize(800, 600))
        assertEquals(1, AvatarGeometry.sampleSize(4000, 1500))
        assertEquals(2, AvatarGeometry.sampleSize(4000, 2048))
        assertEquals(4, AvatarGeometry.sampleSize(8000, 4096))
    }

    @Test
    fun squareIsCentred() {
        assertEquals(Triple(500, 0, 1000), AvatarGeometry.centreSquare(2000, 1000))
        assertEquals(Triple(0, 250, 500), AvatarGeometry.centreSquare(500, 1000))
        assertEquals(Triple(0, 0, 300), AvatarGeometry.centreSquare(300, 300))
    }

    @Test
    fun outputIsNeverUpscaledAndNeverAboveTheMaximum() {
        assertEquals(300, AvatarGeometry.outputSide(300))
        assertEquals(1024, AvatarGeometry.outputSide(1024))
        assertEquals(1024, AvatarGeometry.outputSide(3000))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AvatarImageProcessorTest {
    @get:Rule val folder = TemporaryFolder()

    private val context =
        androidx.test.core.app.ApplicationProvider
            .getApplicationContext<android.content.Context>()
    private val processor = AvatarImageProcessor(context)

    private fun jpeg(
        width: Int,
        height: Int,
        withGps: Boolean = false,
    ): Uri {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
        val file = folder.newFile("photo-${System.nanoTime()}.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        if (withGps) {
            ExifInterface(file.absolutePath).apply {
                setAttribute(ExifInterface.TAG_GPS_LATITUDE, "52/1,31/1,0/1")
                setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
                setAttribute(ExifInterface.TAG_MAKE, "SecretPhone")
                saveAttributes()
            }
        }
        return Uri.fromFile(file)
    }

    private fun decode(bytes: ByteArray) = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)

    @Test
    fun largePhotoBecomesASquareWebpNoLargerThanTheMaximum() {
        val bytes = processor.process(jpeg(3000, 2000))!!
        // Robolectric's native bitmap has no WebP encoder and falls back to PNG; on a phone this is "RIFF....WEBP".
        assertTrue(bytes.size > 8)
        val result = decode(bytes)
        assertEquals(result.width, result.height)
        assertTrue(result.width <= AVATAR_MAX_PX)
        assertTrue(result.width >= 1000)
    }

    @Test
    fun smallPhotoIsCroppedButNotUpscaled() {
        val result = decode(processor.process(jpeg(400, 300))!!)
        assertEquals(300, result.width)
        assertEquals(300, result.height)
    }

    @Test
    fun exifDataIsNotInTheResult() {
        val bytes = processor.process(jpeg(800, 800, withGps = true))!!
        val text = String(bytes, Charsets.ISO_8859_1)
        assertFalse(text.contains("SecretPhone"))
        assertFalse(text.contains("EXIF"))
    }

    /** The bug behind "This photo can't be read": on a phone every pick was rejected, whatever the picture. */
    @Test
    fun aPhotoIsReadWhenTheSizeOnlyDecodeReturnsNoBitmap() {
        val robolectric = processor.decode
        processor.decode = { stream, options -> robolectric(stream, options).takeUnless { options.inJustDecodeBounds } }
        assertNotNull(processor.process(jpeg(400, 300)))
    }

    /** L2: a picture whose rotation tag cannot be read is used as it is. */
    @Test
    fun aPhotoWhoseRotationCannotBeReadIsStillUsed() {
        val bytes = File(jpeg(400, 300).path!!).readBytes()
        val uri = Uri.parse("content://photos/unreadable-rotation")
        var opened = 0
        shadowOf(context.contentResolver).registerInputStreamSupplier(uri) {
            // Two decodes read the picture; the third open is for the rotation.
            if (++opened < 3) bytes.inputStream() else unreadableStream()
        }
        assertNotNull(processor.process(uri))
        assertEquals(3, opened)
    }

    private fun unreadableStream() =
        object : java.io.InputStream() {
            override fun read(): Int = throw SecurityException("gone")
        }

    /** L2: a refused photo leaves the kind of error in the log, and nothing about the file. */
    @Test
    fun aRefusedPhotoIsLoggedWithoutItsName() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val uploads = AvatarUploads(context, processor, { error("nothing is queued") }, env.session)
            FloveLog.clear()

            val result = uploads.prepareAndQueue(Uri.fromFile(File(folder.root, "holiday-with-sam.jpg")))

            assertEquals(AvatarPrepareResult.Unreadable, result)
            val log = FloveLog.snapshot().joinToString()
            assertTrue(log, log.contains("photo not read: FileNotFoundException"))
            assertFalse(log, log.contains("holiday-with-sam"))
            env.close()
        }

    @Test
    fun aMissingFileGivesNull() {
        assertNull(runCatching { processor.process(Uri.fromFile(File(folder.root, "gone.jpg"))) }.getOrNull())
    }
}

@RunWith(RobolectricTestRunner::class)
class AvatarUploaderTest {
    @get:Rule val folder = TemporaryFolder()

    private fun TestScope.env() = DataTestEnv(backgroundScope)

    private fun photo(name: String = "abc123") = folder.newFile("$name.webp").apply { writeBytes(byteArrayOf(1, 2, 3)) }

    @Test
    fun uploadsToTheUsersFolderThenPointsTheProfileAtIt() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val file = photo("abc123")
            assertEquals(Outcome.Success(Unit), env.uploader.upload(file, "me"))

            assertEquals(setOf("me/abc123.webp"), env.storageSource.uploaded.keys)
            assertEquals("me/abc123.webp", env.profileSource.profiles["me"]?.avatarPath)
            assertFalse("the local copy is removed", file.exists())
            env.close()
        }

    /** M1: the file arrived, saving the profile failed; the retry must not be refused as a duplicate. */
    @Test
    fun aRetryAfterTheFileArrivedStillSetsThePicture() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val file = photo("abc123")
            env.profileSource.error = java.io.IOException("offline")
            assertEquals(Outcome.Failure(FloveError.Network), env.uploader.upload(file, "me"))
            assertEquals(setOf("me/abc123.webp"), env.storageSource.uploaded.keys)

            env.profileSource.error = null
            assertEquals(Outcome.Success(Unit), env.uploader.upload(file, "me"))
            assertEquals("me/abc123.webp", env.profileSource.profiles["me"]?.avatarPath)
            env.close()
        }

    @Test
    fun theOldPictureIsDeletedAfterTheNewOneIsSaved() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.profileSource.profiles["me"] = ME.copy(avatarPath = "me/old.webp")
            env.profiles.refreshMe()
            env.storageSource.uploaded["me/old.webp"] = byteArrayOf(9)

            env.uploader.upload(photo("new"), "me")

            assertEquals(listOf("me/old.webp"), env.storageSource.deleted)
            assertEquals(setOf("me/new.webp"), env.storageSource.uploaded.keys)
            env.close()
        }

    @Test
    fun aFailedUploadKeepsTheFileAndTheOldPicture() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.storageSource.uploadError = java.io.IOException("offline")
            val file = photo()
            val result = env.uploader.upload(file, "me")
            assertEquals(Outcome.Failure(FloveError.Network), result)
            assertTrue(file.exists())
            assertNull(env.profileSource.profiles["me"]?.avatarPath)
            env.close()
        }

    @Test
    fun aMissingFileCountsAsDone() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            assertEquals(Outcome.Success(Unit), env.uploader.upload(File(folder.root, "gone.webp"), "me"))
            env.close()
        }

    @Test
    fun signedOutMeansUnauthorized() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.auth.state.value = SessionState.SignedOut
            assertEquals(Outcome.Failure(FloveError.Unauthorized), env.uploader.upload(photo(), "me"))
            env.close()
        }

    @Test
    fun aPhotoOfAnotherUserIsDroppedNotUploaded_H4() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val file = photo("ada")
            // Ada picked it, signed out, and somebody else is signed in when the work runs
            env.auth.state.value = SessionState.SignedIn("somebody-else")
            assertEquals(Outcome.Failure(FloveError.Unauthorized), env.uploader.upload(file, "me"))
            assertTrue("nothing was uploaded", env.storageSource.uploaded.isEmpty())
            assertFalse("the photo is deleted", file.exists())
            env.close()
        }

    @Test
    fun anUnknownSessionAsksForARetryInsteadOfFailingForGood_H5() =
        runTest(UnconfinedTestDispatcher()) {
            // a cold start: the stored session has not loaded yet
            val env = DataTestEnv(backgroundScope, startState = SessionState.Unknown)
            env.uploader.sessionWaitMs = 50
            val file = photo()
            assertEquals(Outcome.Failure(FloveError.Network), env.uploader.upload(file, "me"))
            assertTrue("the photo is kept for the retry", file.exists())
            env.close()
        }

    @Test
    fun theUploadWaitsForTheStoredSessionToLoad_H5() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope, startState = SessionState.Unknown)
            val result = async { env.uploader.upload(photo("abc"), "me") }
            env.auth.state.value = SessionState.SignedIn("me")
            assertEquals(Outcome.Success(Unit), result.await())
            assertEquals(setOf("me/abc.webp"), env.storageSource.uploaded.keys)
            env.close()
        }
}

@RunWith(RobolectricTestRunner::class)
class SignedUrlsTest {
    private fun TestScope.env() = DataTestEnv(backgroundScope)

    @Test
    fun theUrlIsReusedUntilShortlyBeforeItExpires() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val first = env.signedUrls.avatar("me/a.webp")
            assertNotNull(first)
            env.clock.current = env.clock.current.plus(Duration.ofMinutes(49))
            assertEquals(first, env.signedUrls.avatar("me/a.webp"))
            assertEquals(1, env.storageSource.signCalls)

            env.clock.current = env.clock.current.plus(Duration.ofMinutes(2))
            assertFalse(first == env.signedUrls.avatar("me/a.webp"))
            assertEquals(2, env.storageSource.signCalls)
            env.close()
        }

    // A photo without a small version still shows: lists and thumbnails fall back to the full photo.
    @Test
    fun aMissingSmallPhotoIsAnsweredWithTheFullPhoto() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.storageSource.missing += "c/memories/m/a_s.webp"

            val url = env.signedUrls.memoryPhoto("c/memories/m/a_s.webp")

            assertTrue(url, url?.contains("c/memories/m/a.webp") == true)
            env.close()
        }

    @Test
    fun aSmallPhotoThatExistsIsUsedAsIs() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()

            val url = env.signedUrls.memoryPhoto("c/memories/m/a_s.webp")

            assertTrue(url, url?.contains("a_s.webp") == true)
            env.close()
        }

    @Test
    fun aMissingFullPhotoStaysMissing() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.storageSource.missing += "c/memories/m/a.webp"

            assertEquals(null, env.signedUrls.memoryPhoto("c/memories/m/a.webp"))
            env.close()
        }

    @Test
    fun eachPathGetsItsOwnUrl() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.signedUrls.avatar("me/a.webp")
            env.signedUrls.avatar("partner/b.webp")
            assertEquals(2, env.storageSource.signCalls)
            env.close()
        }

    @Test
    fun profileStepAndStartDateAreSaved() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.profiles.refreshMe()
            assertEquals(Outcome.Success(Unit), env.profiles.setOnboardingStep(2))
            assertEquals(
                2,
                env.profiles
                    .observeMe()
                    .first()
                    ?.onboardingStep,
            )
            assertEquals(Outcome.Success(Unit), env.profiles.setOnboardingStep(1))
            assertEquals(
                "never lowered",
                2,
                env.profiles
                    .observeMe()
                    .first()
                    ?.onboardingStep,
            )

            val day = java.time.LocalDate.of(2024, 5, 1)
            assertEquals(Outcome.Success(Unit), env.profiles.setTogetherSince(day))
            assertEquals(
                day,
                env.profiles
                    .observeMe()
                    .first()
                    ?.togetherSince,
            )
            env.close()
        }
}
