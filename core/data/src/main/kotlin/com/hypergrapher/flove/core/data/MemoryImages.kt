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

/** A photo as it is uploaded: WebP bytes and their size. */
class EncodedPhoto(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
)

/** Turns a staged photo file into the bytes that are uploaded; fakes stand in for it in tests. */
interface PhotoEncoder {
    /** WebP bytes, at most [MEMORY_PHOTO_MAX_PX] on the long side; null when the file is not an image. */
    fun encode(file: File): EncodedPhoto?
}

/** The maths of the memory photo pipeline, kept apart so it is easy to test. */
internal object MemoryGeometry {
    /** Largest power-of-two sample size that still leaves the long side at or above [maxSide]. */
    fun sampleSize(
        width: Int,
        height: Int,
        maxSide: Int = MEMORY_PHOTO_MAX_PX,
    ): Int {
        var sample = 1
        val longSide = maxOf(width, height)
        while (longSide / (sample * 2) >= maxSide) sample *= 2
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
 * A picked photo becomes a WebP no larger than [MEMORY_PHOTO_MAX_PX] on its long side, upright, at its own shape.
 * Re-encoding drops all EXIF data, GPS included (docs/design/07-premium.md, the privacy rules of 01-architecture.md).
 */
@Singleton
class MemoryImageProcessor
    @Inject
    constructor() : PhotoEncoder {
        @Suppress("ReturnCount")
        override fun encode(file: File): EncodedPhoto? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val options =
                BitmapFactory.Options().apply {
                    inSampleSize = MemoryGeometry.sampleSize(bounds.outWidth, bounds.outHeight)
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
            val (width, height) = MemoryGeometry.fitted(upright.width, upright.height)
            val scaled =
                if (width == upright.width && height == upright.height) {
                    upright
                } else {
                    Bitmap.createScaledBitmap(upright, width, height, true)
                }
            val bytes =
                ByteArrayOutputStream().use { out ->
                    scaled.compress(webpFormat(), MEMORY_WEBP_QUALITY, out)
                    out.toByteArray()
                }
            return EncodedPhoto(bytes, scaled.width, scaled.height)
        }
    }
