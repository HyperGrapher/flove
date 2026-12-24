@file:Suppress("MagicNumber")

package com.hypergrapher.flove.core.testing.film

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment

/**
 * How photos are drawn. A photo named `film/<n>/<width>x<height>` is a painted evening in a plain take. The other
 * passes repeat the same take with every photo black, white, or as a map (red is x, green is y, blue is n), so a
 * later step can put any picture in its place, behind everything that lies on it.
 */
enum class FilmPass {
    Plain,
    Black,
    White,
    Map,
    ;

    companion object {
        val current get() = entries.firstOrNull { it.name.equals(System.getenv("FILM_PASS"), true) } ?: Plain
    }
}

/** Everything without a number is the photo in the letter. */
private const val LETTER_PHOTO = 14

/** The storage path of test photo [n]. */
fun filmPhoto(
    n: Int,
    width: Int = 900,
    height: Int = 1200,
) = "film/$n/${width}x$height"

@OptIn(DelicateCoilApi::class)
class FilmPhotos : ExternalResource() {
    private val drawn = mutableMapOf<String, Bitmap>()

    override fun before() {
        val painted =
            Interceptor { chain ->
                val key = chain.request.memoryCacheKey ?: chain.request.data.toString()
                SuccessResult(
                    image = drawn.getOrPut(key) { filmPicture(key, FilmPass.current) }.asImage(),
                    request = chain.request,
                    dataSource = DataSource.MEMORY_CACHE,
                )
            }
        SingletonImageLoader.setUnsafe(
            ImageLoader
                .Builder(RuntimeEnvironment.getApplication())
                .components { add(painted) }
                .build(),
        )
    }

    override fun after() = SingletonImageLoader.reset()
}

/** The picture of a path made by [filmPhoto], as [pass] shows it. */
fun filmPicture(
    key: String,
    pass: FilmPass,
): Bitmap {
        val parts = Regex("film/(\\d+)/(\\d+)x(\\d+)").find(key)?.groupValues
        val n = parts?.get(1)?.toInt() ?: LETTER_PHOTO
        val w = parts?.get(2)?.toInt() ?: 1200
        val h = parts?.get(3)?.toInt() ?: 900
        return when (pass) {
            FilmPass.Plain -> evening(n, w, h)
            FilmPass.Black -> flat(w, h, 0xFF000000.toInt())
            FilmPass.White -> flat(w, h, 0xFFFFFFFF.toInt())
            FilmPass.Map -> map(n, w, h)
        }
    }

    private fun flat(
        w: Int,
        h: Int,
        color: Int,
    ) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.eraseColor(color) }

    private fun map(
        n: Int,
        w: Int,
        h: Int,
    ): Bitmap {
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                pixels[y * w + x] =
                    (0xFF shl 24) or (x * 255 / (w - 1) shl 16) or (y * 255 / (h - 1) shl 8) or (n * 8 + 4)
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun evening(
        n: Int,
        w: Int,
        h: Int,
    ): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader =
                LinearGradient(0f, 0f, 0f, h.toFloat(), SKIES[n % SKIES.size], null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            paint.shader = null
            paint.color = 0xFFFFE1B0.toInt()
            canvas.drawCircle(w * 0.66f, h * 0.42f, h * 0.11f, paint)
            paint.color = 0xFF1B1636.toInt()
            canvas.drawOval(-w * 0.3f, h * 0.66f, w * 0.75f, h * 1.4f, paint)
            canvas.drawOval(w * 0.35f, h * 0.74f, w * 1.4f, h * 1.5f, paint)
        }

private val SKIES =
            listOf(
                intArrayOf(0xFF3B2A7A.toInt(), 0xFFE8457A.toInt(), 0xFFFFA26B.toInt()),
                intArrayOf(0xFF16325C.toInt(), 0xFF5B7BD5.toInt(), 0xFFF3B8C8.toInt()),
                intArrayOf(0xFF241845.toInt(), 0xFF7B4BD0.toInt(), 0xFFF07FA8.toInt()),
            )
