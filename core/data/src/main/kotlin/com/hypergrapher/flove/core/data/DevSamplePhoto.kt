package com.hypergrapher.flove.core.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import java.io.ByteArrayOutputStream

/**
 * The photo the Test partner's memories get (dev builds only): a soft gradient, encoded like every memory photo
 * (WebP, [MEMORY_WEBP_QUALITY]). Generated here, so the bot needs no bundled image.
 */
internal object DevSamplePhoto {
    const val WIDTH = 960
    const val HEIGHT = 640

    private val FROM = 0xFF6D4AFF.toInt()
    private val TO = 0xFFE8457A.toInt()

    fun encode(): EncodedPhoto {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val paint =
            Paint().apply {
                shader = LinearGradient(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), FROM, TO, Shader.TileMode.CLAMP)
            }
        Canvas(bitmap).drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
        val bytes =
            ByteArrayOutputStream().use { out ->
                bitmap.compress(webpFormat(), MEMORY_WEBP_QUALITY, out)
                out.toByteArray()
            }
        val small =
            Bitmap.createScaledBitmap(bitmap, MEMORY_SMALL_PX, MEMORY_SMALL_PX * HEIGHT / WIDTH, true)
        val smallBytes =
            ByteArrayOutputStream().use { out ->
                small.compress(webpFormat(), MEMORY_SMALL_WEBP_QUALITY, out)
                out.toByteArray()
            }
        bitmap.recycle()
        small.recycle()
        return EncodedPhoto(bytes, WIDTH, HEIGHT, smallBytes)
    }
}
