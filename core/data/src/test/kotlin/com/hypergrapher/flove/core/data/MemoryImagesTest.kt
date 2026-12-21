package com.hypergrapher.flove.core.data

import android.graphics.Bitmap
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The memory photo maths (pure) and the encoder on real bitmaps (Robolectric's native graphics). */
class MemoryGeometryTest {
    @Test
    fun sampleSizeKeepsTheLongSideAtOrAboveTheMaximum() {
        assertEquals(1, MemoryGeometry.sampleSize(3000, 2000))
        assertEquals(2, MemoryGeometry.sampleSize(4200, 2800))
        assertEquals(4, MemoryGeometry.sampleSize(8200, 6000))
        assertEquals(1, MemoryGeometry.sampleSize(800, 600))
    }

    @Test
    fun fittedKeepsTheShapeAndNeverUpscales() {
        assertEquals(2048 to 1365, MemoryGeometry.fitted(3000, 2000))
        assertEquals(1365 to 2048, MemoryGeometry.fitted(2000, 3000))
        assertEquals(800 to 600, MemoryGeometry.fitted(800, 600))
        assertEquals(2048 to 2048, MemoryGeometry.fitted(2048, 2048))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MemoryImageProcessorTest {
    @get:Rule val folder = TemporaryFolder()

    private val processor = MemoryImageProcessor()

    private fun jpeg(
        name: String,
        width: Int,
        height: Int,
    ): File {
        val file = folder.newFile(name)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return file
    }

    @Test
    fun aLargePhotoIsScaledToTheMaximumAndKeepsItsShape() {
        val encoded = processor.encode(jpeg("large.jpg", 5000, 3750))!!

        assertEquals(2048, maxOf(encoded.width, encoded.height))
        assertEquals(1536, encoded.height)
        assertTrue(encoded.bytes.isNotEmpty())
    }

    // M5: a small file for the lists, at most 480 px on its long side, with the same shape.
    @Test
    fun everyPhotoComesWithASmallVersion() {
        val encoded = processor.encode(jpeg("small-version.jpg", 5000, 3750))!!

        assertTrue(encoded.small.isNotEmpty())
        val small = android.graphics.BitmapFactory.decodeByteArray(encoded.small, 0, encoded.small.size)
        assertEquals(480, maxOf(small.width, small.height))
        assertEquals(360, minOf(small.width, small.height))
    }

    // M1: decoding at a power-of-two sample may end up to 5% under the maximum, never more.
    @Test
    fun aFourThousandPixelPhotoDecodesAtHalfSize() {
        val encoded = processor.encode(jpeg("four-k.jpg", 4000, 3000))!!

        assertEquals(2000 to 1500, encoded.width to encoded.height)
    }

    @Test
    fun aSmallPhotoIsNotUpscaled() {
        val encoded = processor.encode(jpeg("small.jpg", 640, 480))!!

        assertEquals(640 to 480, encoded.width to encoded.height)
    }

    @Test
    fun theLocationOfThePictureIsNotInTheResult() {
        val source = jpeg("located.jpg", 300, 200)
        ExifInterface(source).apply {
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "52/1,31/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
            saveAttributes()
        }
        val encoded = processor.encode(source)!!
        val out = folder.newFile("out.webp").apply { writeBytes(encoded.bytes) }

        assertNull(ExifInterface(out).getAttribute(ExifInterface.TAG_GPS_LATITUDE))
    }

    @Test
    fun aFileThatIsNoImageGivesNull() {
        val text = folder.newFile("note.jpg").apply { writeText("not a picture") }

        assertNull(processor.encode(text))
    }
}
