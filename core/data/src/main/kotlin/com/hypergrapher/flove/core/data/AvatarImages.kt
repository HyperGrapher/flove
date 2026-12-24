package com.hypergrapher.flove.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Longest side of a stored avatar. */
const val AVATAR_MAX_PX = 1024
private const val WEBP_QUALITY = 80
private const val CIRCLE_RIGHT_ANGLE = 90f
private const val STRAIGHT = 180f
private const val TURN_270 = 270f

/** Pure maths of the avatar pipeline, kept apart so it is easy to test. */
internal object AvatarGeometry {
    /** Largest power-of-two sample size that still leaves both sides at or above [target]. */
    fun sampleSize(
        width: Int,
        height: Int,
        target: Int = AVATAR_MAX_PX,
    ): Int {
        var sample = 1
        val shortSide = minOf(width, height)
        while (shortSide / (sample * 2) >= target) sample *= 2
        return sample
    }

    /** Centre square of a [width] x [height] image: left, top, side. */
    fun centreSquare(
        width: Int,
        height: Int,
    ): Triple<Int, Int, Int> {
        val side = minOf(width, height)
        return Triple((width - side) / 2, (height - side) / 2, side)
    }

    /** The side the square is scaled to: never larger than [AVATAR_MAX_PX], never upscaled. */
    fun outputSide(side: Int): Int = minOf(side, AVATAR_MAX_PX)
}

/**
 * Turns a picked photo into the file we upload: decoded with downsampling, turned upright, centre-cropped to a
 * square, at most [AVATAR_MAX_PX], re-encoded as WebP (quality 80). Re-encoding drops all EXIF data, GPS included.
 */
@Singleton
class AvatarImageProcessor
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        /**
         * The decoder, replaceable by tests: a size-only decode returns no bitmap on a phone, but Robolectric returns
         * one.
         */
        internal var decode: (InputStream, BitmapFactory.Options) -> Bitmap? =
            { stream, options -> BitmapFactory.decodeStream(stream, null, options) }

        /** Returns WebP bytes, or null when the picked file cannot be read as an image. */
        @Suppress("ReturnCount")
        fun process(uri: Uri): ByteArray? {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            // A size-only decode returns no bitmap on a phone, so only a stream that will not open ends here.
            val boundsStream = resolver.openInputStream(uri) ?: return null
            boundsStream.use { decode(it, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val options =
                BitmapFactory.Options().apply {
                    inSampleSize =
                        AvatarGeometry.sampleSize(bounds.outWidth, bounds.outHeight)
                }
            val decoded =
                resolver.openInputStream(uri)?.use { decode(it, options) } ?: return null
            // A rotation that cannot be read is no reason to refuse the photo (as for memories).
            val orientation =
                runCatching {
                    resolver.openInputStream(uri)?.use {
                        ExifInterface(it)
                            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                    }
                }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
            val upright = decoded.rotated(orientation)
            val (left, top, side) = AvatarGeometry.centreSquare(upright.width, upright.height)
            val square = Bitmap.createBitmap(upright, left, top, side, side)
            val outputSide = AvatarGeometry.outputSide(side)
            val scaled =
                if (outputSide ==
                    side
                ) {
                    square
                } else {
                    Bitmap.createScaledBitmap(square, outputSide, outputSide, true)
                }
            return ByteArrayOutputStream().use { out ->
                scaled.compress(webpFormat(), WEBP_QUALITY, out)
                out.toByteArray()
            }
        }
    }

/** The lossy WebP format: `WEBP_LOSSY` from API 30, the only WebP encoder before it. Shared by both photo pipelines. */
@Suppress("DEPRECATION") // WEBP is the only WebP encoder before API 30
internal fun webpFormat() =
    if (Build.VERSION.SDK_INT >=
        Build.VERSION_CODES.R
    ) {
        Bitmap.CompressFormat.WEBP_LOSSY
    } else {
        Bitmap.CompressFormat.WEBP
    }

/** Turns the picture upright as its EXIF orientation says; the re-encode that follows drops the tag itself. */
internal fun Bitmap.rotated(orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> {
            matrix.postRotate(CIRCLE_RIGHT_ANGLE)
        }

        ExifInterface.ORIENTATION_ROTATE_180 -> {
            matrix.postRotate(STRAIGHT)
        }

        ExifInterface.ORIENTATION_ROTATE_270 -> {
            matrix.postRotate(TURN_270)
        }

        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> {
            matrix.postScale(-1f, 1f)
        }

        ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
            matrix.postScale(1f, -1f)
        }

        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(CIRCLE_RIGHT_ANGLE)
            matrix.postScale(-1f, 1f)
        }

        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(TURN_270)
            matrix.postScale(-1f, 1f)
        }

        else -> {
            return this
        }
    }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}
