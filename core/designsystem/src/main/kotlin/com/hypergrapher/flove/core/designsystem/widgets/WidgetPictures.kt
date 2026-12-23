package com.hypergrapher.flove.core.designsystem.widgets

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import com.hypergrapher.flove.core.model.widget.WidgetStyle
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Large text grows on a widget too, but only as far as its fixed size can hold. */
private const val MAX_FONT_SCALE = 1.3f

/** Three pixels per dp are sharp on every phone. */
private const val MAX_DENSITY = 3f

/** The surface is soft gradients and a glow, and is stretched to the widget anyway: half the resolution is enough. */
private const val MAX_BACKDROP_DENSITY = 1.5f

/**
 * The most pixels of the words and art of one size (900 KB). A widget sends one set of pictures per size the launcher
 * reports, and a launcher has a memory budget for them: under 3 MB for portrait and landscape together, even for a
 * widget as large as it gets (review M18 M3, D-305). Only large sizes come to this; the usual ones keep full density.
 */
private const val MAX_CONTENT_PIXELS = 225_000f

/** The faces of the widgets as bitmaps, without a composition or a window: a broadcast can ask for them. */
class WidgetPictures(
    context: Context,
) {
    private val screen = context.resources.displayMetrics.density
    private val fontScale =
        context.resources.configuration.fontScale
            .coerceIn(1f, MAX_FONT_SCALE)
    private val fonts = createFontFamilyResolver(context)
    private val density = Density(screen.coerceAtMost(MAX_DENSITY), fontScale)
    private val ink = inkAt(density)

    private fun inkAt(at: Density) = WidgetInk(TextMeasurer(fonts, at, LayoutDirection.Ltr))

    /** The surface under [face]; it may be stretched a little to the widget's real size. */
    fun backdrop(
        style: WidgetStyle,
        face: WidgetFace,
        size: DpSize,
        corner: Dp,
    ): Bitmap {
        val soft = Density(screen.coerceAtMost(MAX_BACKDROP_DENSITY), fontScale)
        return picture(size, soft) { with(ink) { backdrop(style, face, corner.toPx()) } }
    }

    /** What is on it, on a clear ground; must keep its proportions. */
    fun content(
        style: WidgetStyle,
        face: WidgetFace,
        size: DpSize,
    ): Bitmap {
        val fits = sqrt(MAX_CONTENT_PIXELS / (size.width.value * size.height.value))
        val at = Density(minOf(density.density, fits), fontScale)
        val drawing = if (at.density < density.density) inkAt(at) else ink
        return picture(size, at) { with(drawing) { content(style, face) } }
    }

    fun heartButton(
        style: WidgetStyle,
        state: HeartState,
    ): Bitmap = square(WidgetSpec.HEART) { with(ink) { heartButton(style, state) } }

    fun badge(style: WidgetStyle): Bitmap = square(WidgetSpec.BADGE) { with(ink) { badge(style) } }

    fun chevron(style: WidgetStyle): Bitmap = square(WidgetSpec.CHEVRON) { with(ink) { chevron(style) } }

    private fun square(
        side: Dp,
        draw: DrawScope.() -> Unit,
    ) = picture(DpSize(side, side), density, draw)

    private fun picture(
        size: DpSize,
        density: Density,
        draw: DrawScope.() -> Unit,
    ): Bitmap {
        val width = (size.width.value * density.density).roundToInt().coerceAtLeast(1)
        val height = (size.height.value * density.density).roundToInt().coerceAtLeast(1)
        val image = ImageBitmap(width, height)
        CanvasDrawScope().draw(
            density,
            LayoutDirection.Ltr,
            Canvas(image),
            Size(width.toFloat(), height.toFloat()),
            draw,
        )
        return image.asAndroidBitmap()
    }
}
