package com.hypergrapher.flove.feature.memories

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import org.junit.rules.ExternalResource

/** Answers every photo with a small painted evening, at once and without a network, so screenshots show photos. */
@OptIn(DelicateCoilApi::class)
class PaintedPhotos : ExternalResource() {
    override fun before() {
        val painted =
            Interceptor { chain ->
                val key = chain.request.memoryCacheKey.orEmpty()
                SuccessResult(
                    image = evening(SKIES[Math.floorMod(key.hashCode(), SKIES.size)]).asImage(),
                    request = chain.request,
                    // no crossfade for what comes from memory
                    dataSource = DataSource.MEMORY_CACHE,
                )
            }
        SingletonImageLoader.setUnsafe(
            ImageLoader
                .Builder(ApplicationProvider.getApplicationContext())
                .components { add(painted) }
                .build(),
        )
    }

    override fun after() = SingletonImageLoader.reset()

    private fun evening(sky: IntArray): Bitmap =
        Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = LinearGradient(0f, 0f, 0f, HEIGHT.toFloat(), sky, null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
            paint.shader = null
            paint.color = SUN
            canvas.drawCircle(WIDTH * 0.66f, HEIGHT * 0.42f, HEIGHT * 0.11f, paint)
            paint.color = HILL
            canvas.drawOval(-WIDTH * 0.3f, HEIGHT * 0.66f, WIDTH * 0.75f, HEIGHT * 1.4f, paint)
            canvas.drawOval(WIDTH * 0.35f, HEIGHT * 0.74f, WIDTH * 1.4f, HEIGHT * 1.5f, paint)
        }

    private companion object {
        const val WIDTH = 400
        const val HEIGHT = 300
        const val SUN = 0xFFFFE1B0.toInt()
        const val HILL = 0xFF1B1636.toInt()
        val SKIES =
            listOf(
                intArrayOf(0xFF3B2A7A.toInt(), 0xFFE8457A.toInt(), 0xFFFFA26B.toInt()),
                intArrayOf(0xFF16325C.toInt(), 0xFF5B7BD5.toInt(), 0xFFF3B8C8.toInt()),
                intArrayOf(0xFF241845.toInt(), 0xFF7B4BD0.toInt(), 0xFFF07FA8.toInt()),
            )
    }
}
