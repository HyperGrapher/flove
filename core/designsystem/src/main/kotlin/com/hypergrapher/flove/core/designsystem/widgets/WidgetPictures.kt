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

/** Large text grows on a widget too, but only as far as its fixed size can hold. */
private const val MAX_FONT_SCALE = 1.3f

/**
 * Three pixels per dp are sharp on every phone, and keep the pictures of a widget (two sizes, portrait and landscape)
 * far from the limit a launcher has for them.
 */
private const val MAX_DENSITY = 3f

/** The faces of the widgets as bitmaps, without a composition or a window: a broadcast can ask for them. */
class WidgetPictures(
    context: Context,
) {
    private val density =
        Density(
            context.resources.displayMetrics.density
                .coerceAtMost(MAX_DENSITY),
            context.resources.configuration.fontScale
                .coerceIn(1f, MAX_FONT_SCALE),
        )
    private val ink = WidgetInk(TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr))

    /** The surface under [face]; it may be stretched a little to the widget's real size. */
    fun backdrop(
        style: WidgetStyle,
        face: WidgetFace,
        size: DpSize,
        corner: Dp,
    ): Bitmap = picture(size) { with(ink) { backdrop(style, face, corner.toPx()) } }

    /** What is on it, on a clear ground; must keep its proportions. */
    fun content(
        style: WidgetStyle,
        face: WidgetFace,
        size: DpSize,
    ): Bitmap = picture(size) { with(ink) { content(style, face) } }

    fun heartButton(
        style: WidgetStyle,
        state: HeartState,
    ): Bitmap = square(WidgetSpec.HEART) { with(ink) { heartButton(style, state) } }

    fun badge(style: WidgetStyle): Bitmap = square(WidgetSpec.BADGE) { with(ink) { badge(style) } }

    fun chevron(style: WidgetStyle): Bitmap = square(WidgetSpec.CHEVRON) { with(ink) { chevron(style) } }

    private fun square(
        side: Dp,
        draw: DrawScope.() -> Unit,
    ) = picture(DpSize(side, side), draw)

    private fun picture(
        size: DpSize,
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
