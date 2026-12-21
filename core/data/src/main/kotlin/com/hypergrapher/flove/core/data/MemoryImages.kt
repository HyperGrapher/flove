package com.hypergrapher.flove.core.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** Longest side of a stored memory photo (docs/design/01-architecture.md §7). */
const val MEMORY_PHOTO_MAX_PX = 2048
internal const val MEMORY_WEBP_QUALITY = 80

/** Longest side of the small version that grids, covers and thumbnails load (review M11 M5). */
const val MEMORY_SMALL_PX = 480
internal const val MEMORY_SMALL_WEBP_QUALITY = 75

/** A photo as it is uploaded: WebP bytes and their size, and the small version's bytes. */
class EncodedPhoto(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
    val small: ByteArray = bytes,
)

/** Turns a staged photo file into the bytes that are uploaded; fakes stand in for it in tests. */
interface PhotoEncoder {
    /** WebP bytes, at most [MEMORY_PHOTO_MAX_PX] on the long side; null when the file is not an image. */
    fun encode(file: File): EncodedPhoto?
}

/** The maths of the memory photo pipeline, kept apart so it is easy to test. */
internal object MemoryGeometry {
    /** How far under [MEMORY_PHOTO_MAX_PX] a decode may land, so a 4032 px photo takes one halving (2016 px). */
    private const val DECODE_TOLERANCE = 0.95

    /**
     * Largest power-of-two sample size that keeps the long side near or above [maxSide] (at most 5% under it). A
     * 4032 x 3024 photo decodes at 2016 x 1512 instead of a 48 MB full-size bitmap (review M11 M1).
     */
    fun sampleSize(
        width: Int,
        height: Int,
        maxSide: Int = MEMORY_PHOTO_MAX_PX,
    ): Int {
        var sample = 1
        val longSide = maxOf(width, height)
        while (longSide / (sample * 2) >= maxSide * DECODE_TOLERANCE) sample *= 2
        return sample
    }

    /** The size a photo is scaled to: the long side at most [maxSide], the shape kept, never upscaled. */
    fun fitted(
        width: Int,
        height: Int,
        maxSide: Int = MEMORY_PHOTO_MAX_PX,
    ): Pair<Int, Int> {
        val longSide = maxOf(width, height)
        if (longSide <= maxSide) return width to height
        val scale = maxSide.toDouble() / longSide
        return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
    }
}

/**
 * A picked photo becomes a WebP no larger than [MEMORY_PHOTO_MAX_PX] on its long side, upright, at its own shape, and
 * a small WebP of [MEMORY_SMALL_PX]. Re-encoding drops all EXIF data, GPS included (docs/design/07-premium.md, the
 * privacy rules of 01-architecture.md). A file that cannot be decoded, or that runs out of memory, gives null: the
 * photo is dropped like a file that is not an image (review M11 M1).
 */
@Singleton
class MemoryImageProcessor
    @Inject
    constructor() : PhotoEncoder {
        @Suppress("ReturnCount", "TooGenericExceptionCaught")
        override fun encode(file: File): EncodedPhoto? =
            try {
                encodeOrNull(file)
            } catch (e: Exception) {
                android.util.Log.w("MemoryImages", "A photo could not be encoded: ${e.javaClass.simpleName}")
                null
            } catch (e: OutOfMemoryError) {
                android.util.Log.w("MemoryImages", "A photo was too large to encode: ${e.javaClass.simpleName}")
                null
            }

        @Suppress("ReturnCount")
        private fun encodeOrNull(file: File): EncodedPhoto? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val options =
                BitmapFactory.Options().apply {
                    inSampleSize = MemoryGeometry.sampleSize(bounds.outWidth, bounds.outHeight)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
            val decoded = BitmapFactory.decodeFile(file.path, options) ?: return null
            val orientation =
                runCatching {
                    ExifInterface(file).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val upright = decoded.rotated(orientation)
            if (upright !== decoded) decoded.recycle()
            val full = upright.fittedTo(MEMORY_PHOTO_MAX_PX)
            val small = full.fittedTo(MEMORY_SMALL_PX)
            val fullBytes = full.webp(MEMORY_WEBP_QUALITY)
            val smallBytes = small.webp(MEMORY_SMALL_WEBP_QUALITY)
            val result = EncodedPhoto(fullBytes, full.width, full.height, smallBytes)
            // Each bitmap is freed once, whichever of them is the same object as the one before it.
            setOf(upright, full, small).forEach { it.recycle() }
            return result
        }

        private fun Bitmap.fittedTo(maxSide: Int): Bitmap {
            val (width, height) = MemoryGeometry.fitted(this.width, this.height, maxSide)
            return if (width == this.width && height == this.height) {
                this
            } else {
                Bitmap.createScaledBitmap(this, width, height, true)
            }
        }

        private fun Bitmap.webp(quality: Int): ByteArray =
            ByteArrayOutputStream().use { out ->
                compress(webpFormat(), quality, out)
                out.toByteArray()
            }
    }
