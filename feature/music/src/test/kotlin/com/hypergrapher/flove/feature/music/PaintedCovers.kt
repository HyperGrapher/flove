package com.hypergrapher.flove.feature.music

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import org.junit.rules.ExternalResource

/** Answers every cover with a painted 4:3 picture between black bars, like a video's, at once and without a network. */
@OptIn(DelicateCoilApi::class)
class PaintedCovers : ExternalResource() {
    override fun before() {
        val painted =
            Interceptor { chain ->
                SuccessResult(barred().asImage(), chain.request, DataSource.MEMORY_CACHE)
            }
        SingletonImageLoader.setUnsafe(
            ImageLoader
                .Builder(ApplicationProvider.getApplicationContext())
                .components { add(painted) }
                .build(),
        )
    }

    override fun after() = SingletonImageLoader.reset()

    private fun barred(): Bitmap =
        Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            canvas.drawColor(BLACK)
            paint.color = ORANGE
            canvas.drawRect(0f, BAR, WIDTH.toFloat(), HEIGHT - BAR, paint)
            paint.color = CREAM
            canvas.drawCircle(WIDTH / 2f, HEIGHT / 2f, HEIGHT / 5f, paint)
        }

    private companion object {
        const val WIDTH = 480
        const val HEIGHT = 360
        const val BAR = 45f
        const val BLACK = 0xFF000000.toInt()
        const val ORANGE = 0xFFF4511E.toInt()
        const val CREAM = 0xFFFFF3E0.toInt()
    }
}
