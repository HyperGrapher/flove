@file:Suppress("MagicNumber")

package com.hypergrapher.flove.widget

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import com.hypergrapher.flove.core.model.rituals.Feeling
import com.hypergrapher.flove.core.model.widget.WidgetNext
import com.hypergrapher.flove.core.model.widget.WidgetPerson
import com.hypergrapher.flove.core.model.widget.WidgetStyle
import com.hypergrapher.flove.core.testing.film.FilmGames
import com.hypergrapher.flove.core.testing.film.FilmPass
import com.hypergrapher.flove.core.testing.film.filmPhoto
import com.hypergrapher.flove.core.testing.film.filmPicture
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The real widgets as pictures without a wallpaper, so the film can lay them on a home screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WidgetsFilm {
    private class Shown(
        private val kind: WidgetKind,
        private val board: com.hypergrapher.flove.core.model.widget.WidgetBoard,
        private val photos: FacePhotos,
        private val note: NudgeNote?,
        private val language: Context,
    ) : GlanceAppWidget() {
        override val sizeMode = SizeMode.Exact

        override suspend fun provideGlance(
            context: Context,
            id: GlanceId,
        ) = provideContent { WidgetLayer(language, kind, board, WidgetStyle.Love, photos, note) }
    }

    private val since = LocalDate.parse(System.getenv("FILM_SINCE") ?: "2025-10-30")
    private val meet = LocalDate.parse(System.getenv("FILM_MEET") ?: "2027-01-15")
    private val today = LocalDate.of(2026, 12, 24)

    private val evening = java.time.Instant.parse("2026-12-24T17:41:00Z")

    private val board =
        Boards.together.copy(
            me = WidgetPerson(FilmGames.ME, null),
            partner = WidgetPerson(FilmGames.PARTNER, null),
            days = ChronoUnit.DAYS.between(since, today),
            since = since,
            next =
                Boards.next(
                    WidgetNext.Countdown.Days(ChronoUnit.DAYS.between(today, meet)),
                    "See you at the airport",
                    meet,
                ),
            feeling = Feeling("miss_you", evening.minus(Duration.ofMinutes(9)), evening.plus(Duration.ofHours(4))),
        )

    @Test
    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    fun widgets() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Istanbul"))
        val out = File(System.getenv("FILM_OUT") ?: return, "widgets").apply { mkdirs() }
        RuntimeEnvironment.setQualifiers("+en-w412dp-h915dp-xxxhdpi")
        android.provider.Settings.System.putString(
            RuntimeEnvironment.getApplication().contentResolver,
            android.provider.Settings.System.TIME_12_24,
            "24",
        )
        val controller = Robolectric.buildActivity(Activity::class.java)
        controller.get().setTheme(android.R.style.Theme_Material_NoActionBar)
        val activity = controller.setup().get()
        val density = activity.resources.displayMetrics.density
        FilmPass.entries.forEach { pass ->
            val photos =
                FacePhotos(
                    filmPicture(filmPhoto(1, 600, 600), pass).asImageBitmap(),
                    filmPicture(filmPhoto(2, 600, 600), pass).asImageBitmap(),
                )
            WidgetKind.entries.forEach { kind ->
                listOf(null, NudgeNote.Sent).forEach { note ->
                    val size = if (kind.ordinal < 2) DpSize(182.dp, 186.dp) else DpSize(379.dp, 88.dp)
                    val views =
                        runBlocking { Shown(kind, board, photos, note, activity).compose(activity, size = size) }
                    val host = FrameLayout(activity)
                    host.addView(views.apply(activity, host))
                    val w = (size.width.value * density).toInt()
                    val h = (size.height.value * density).toInt()
                    host.measure(
                        View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
                    )
                    host.layout(0, 0, w, h)
                    val picture = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    host.draw(Canvas(picture))
                    val name = "${kind.name.lowercase()}${if (note == null) "" else "_sent"}_${pass.name.lowercase()}"
                    File(out, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
        }
    }
}
