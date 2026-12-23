@file:Suppress("MagicNumber") // a drawing: sizes and places on the map

package com.hypergrapher.flove.core.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.hypergrapher.flove.core.designsystem.AvatarImage
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.FloveBrushes
import com.hypergrapher.flove.core.designsystem.FloveColors
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import kotlin.math.ceil

/*
 * The pins as pictures: MapLibre draws bitmaps, not composables. They are painted once with the design tokens and again
 * only when the photo, the name or the label changes.
 */

/** The picture of everything on the map, by its id; empty until painted. */
@Composable
internal fun rememberMapImages(content: MapContent): Map<String, ImageBitmap> {
    val images = remember { mutableStateMapOf<String, ImageBitmap>() }
    content.faces.forEach { face -> key(face.id) { FaceImage(face) { images[face.id] = it } } }
    content.circles.forEach { circle -> key(circle.id) { CircleLabel(circle) { images[circle.id] = it } } }
    content.photos.forEach { photo -> key(photo.id) { PhotoImage(photo) { images[photo.id] = it } } }
    return images
}

/** The photo without its hardware bitmap, which a software canvas cannot draw. */
@Composable
private fun rememberPhoto(image: AvatarImage?): ImageBitmap? {
    val context = LocalContext.current
    val loaded = remember { mutableStateMapOf<String, ImageBitmap>() }
    LaunchedEffect(image?.cacheKey, image?.model) {
        if (image == null || image.cacheKey in loaded) return@LaunchedEffect
        val request =
            ImageRequest
                .Builder(context)
                .data(image.model)
                .memoryCacheKey(image.cacheKey + ":map")
                .diskCacheKey(image.cacheKey)
                .size(PHOTO_PX)
                .allowHardware(false)
                .build()
        val result = SingletonImageLoader.get(context).execute(request)
        if (result is SuccessResult) loaded[image.cacheKey] = result.image.toBitmap().asImageBitmap()
    }
    return image?.let { loaded[it.cacheKey] }
}

private fun paint(
    size: Size,
    density: Density,
    draw: DrawScope.() -> Unit,
): ImageBitmap {
    val bitmap = ImageBitmap(ceil(size.width).toInt().coerceAtLeast(1), ceil(size.height).toInt().coerceAtLeast(1))
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), size, draw)
    return bitmap
}

@Composable
private fun FaceImage(
    face: MapFace,
    onImage: (ImageBitmap) -> Unit,
) {
    val photo = rememberPhoto(face.image)
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val c = FloveTheme.colors
    val initial = FloveTheme.type.label.copy(fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = c.onAccent)
    val tag = FloveTheme.type.mood.copy(color = c.text)
    LaunchedEffect(face.name, face.label, face.live, photo, density) {
        val ring = if (face.tone == AvatarTone.Me) c.violet2 else c.rose
        val letter = measurer.measure(face.name.take(1).uppercase(), initial)
        val label = face.label?.let { measurer.measure(it, tag, maxLines = 1) }
        with(density) {
            val face56 = FACE.toPx()
            val tagHeight = if (label == null) 0f else TAG.toPx() + 5.dp.toPx()
            val tagWidth = (label?.size?.width ?: 0) + 16.dp.toPx()
            val width = maxOf(face56 + 20.dp.toPx(), if (label == null) 0f else tagWidth + 2.dp.toPx())
            val size = Size(width, tagHeight + face56 + TIP.toPx() + GROUND.toPx())
            onImage(
                paint(size, density) {
                    if (label != null) {
                        tag(c, Offset((width - tagWidth) / 2, 0f), tagWidth, TAG.toPx()) {
                            drawText(
                                label,
                                topLeft =
                                    Offset(
                                        (width - label.size.width) / 2,
                                        (TAG.toPx() - label.size.height) / 2,
                                    ),
                            )
                        }
                    }
                    val top = tagHeight
                    val centre = Offset(width / 2, top + face56 / 2)
                    ground(ring, Offset(width / 2, size.height - GROUND.toPx() / 2))
                    tip(ring, centre, face56 / 2)
                    drawCircle(ring, face56 / 2, centre)
                    val inner = face56 / 2 - 3.dp.toPx()
                    val box = Rect(centre, inner)
                    if (photo == null) {
                        translate(box.left, box.top) {
                            drawCircle(
                                if (face.tone == AvatarTone.Me) FloveBrushes.avatarMe else FloveBrushes.avatarPartner,
                                inner,
                                Offset(inner, inner),
                            )
                        }
                        drawText(
                            letter,
                            topLeft = Offset(centre.x - letter.size.width / 2, centre.y - letter.size.height / 2),
                        )
                    } else {
                        clipPath(Path().apply { addOval(box) }) { crop(photo, box) }
                    }
                    if (face.live) {
                        val dot = Offset(centre.x + inner * 0.76f, centre.y - inner * 0.76f)
                        drawCircle(c.bg, 7.dp.toPx(), dot)
                        drawCircle(c.mint, 5.dp.toPx(), dot)
                    }
                },
            )
        }
    }
}

@Composable
private fun CircleLabel(
    circle: MapCircle,
    onImage: (ImageBitmap) -> Unit,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val c = FloveTheme.colors
    val painter = rememberVectorPainter(circle.icon)
    val style: TextStyle = FloveTheme.type.mood.copy(color = if (circle.on) c.text else c.text3)
    LaunchedEffect(circle.name, circle.icon, circle.on, density) {
        with(density) {
            val limit = Constraints(maxWidth = 130.dp.roundToPx())
            val text = measurer.measure(circle.name, style, TextOverflow.Ellipsis, maxLines = 1, constraints = limit)
            val icon = 13.dp.toPx()
            val side = 9.dp.toPx()
            val gap = 5.dp.toPx()
            val height = 24.dp.toPx()
            val width = side * 2 + icon + gap + text.size.width
            onImage(
                paint(Size(width, height), density) {
                    tag(c, Offset.Zero, width, height) {
                        translate(side, (height - icon) / 2) {
                            with(painter) {
                                draw(
                                    Size(icon, icon),
                                    colorFilter = ColorFilter.tint(if (circle.on) c.sky else c.text3),
                                )
                            }
                        }
                        drawText(text, topLeft = Offset(side + icon + gap, (height - text.size.height) / 2))
                    }
                },
            )
        }
    }
}

@Composable
private fun PhotoImage(
    photo: MapPhoto,
    onImage: (ImageBitmap) -> Unit,
) {
    val picture = rememberPhoto(photo.image)
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val c = FloveTheme.colors
    val heart = rememberVectorPainter(FloveIcons.Heart)
    val badge = FloveTheme.type.badge.copy(color = c.onAccent)
    LaunchedEffect(photo.count, picture, density) {
        val number = if (photo.count > 1) measurer.measure(photo.count.toString(), badge) else null
        with(density) {
            val side = FACE.toPx()
            val pad = 8.dp.toPx()
            val size = Size(side + pad * 2, side + pad + TIP.toPx() + GROUND.toPx())
            onImage(
                paint(size, density) {
                    val centre = Offset(size.width / 2, pad + side / 2)
                    ground(c.violet2, Offset(size.width / 2, size.height - GROUND.toPx() / 2))
                    tip(c.text, centre, side / 2)
                    val frame = Rect(centre, side / 2)
                    drawRoundRect(c.text, frame.topLeft, frame.size, CornerRadius(14.dp.toPx()))
                    val inner = frame.deflate(3.dp.toPx())
                    val shape = Path().apply { addRoundRect(RoundRect(inner, CornerRadius(11.dp.toPx()))) }
                    clipPath(shape) {
                        if (picture != null) {
                            crop(picture, inner)
                        } else {
                            drawRect(
                                Brush.linearGradient(
                                    listOf(c.nightViolet, c.nightRose),
                                    inner.topLeft,
                                    inner.bottomRight,
                                ),
                                inner.topLeft,
                                inner.size,
                            )
                            val icon = 22.dp.toPx()
                            translate(centre.x - icon / 2, centre.y - icon / 2) {
                                with(heart) { draw(Size(icon, icon), colorFilter = ColorFilter.tint(c.roseIcon)) }
                            }
                        }
                    }
                    if (number != null) {
                        val at = Offset(frame.right - 2.dp.toPx(), frame.top + 2.dp.toPx())
                        drawCircle(c.bg, 11.dp.toPx(), at)
                        drawCircle(c.rose, 9.dp.toPx(), at)
                        drawText(number, topLeft = Offset(at.x - number.size.width / 2, at.y - number.size.height / 2))
                    }
                },
            )
        }
    }
}

/** A small dark glass label. */
private fun DrawScope.tag(
    c: FloveColors,
    topLeft: Offset,
    width: Float,
    height: Float,
    content: DrawScope.() -> Unit,
) {
    val corner = CornerRadius(height / 2)
    drawRoundRect(c.surface.copy(alpha = 0.92f), topLeft, Size(width, height), corner)
    val line = 1.dp.toPx()
    drawRoundRect(
        c.line2,
        topLeft + Offset(line / 2, line / 2),
        Size(width - line, height - line),
        corner,
        style = Stroke(line),
    )
    content()
}

/** The soft light on the ground under a pin. */
private fun DrawScope.ground(
    color: Color,
    centre: Offset,
) {
    val rx = 14.dp.toPx()
    val ry = GROUND.toPx() / 2
    withTransform({
        translate(centre.x, centre.y)
        scale(1f, ry / rx, Offset.Zero)
    }) {
        drawCircle(
            Brush.radialGradient(listOf(color.copy(alpha = 0.75f), Color.Transparent), Offset.Zero, rx),
            rx,
            Offset.Zero,
        )
    }
}

private fun DrawScope.tip(
    color: Color,
    centre: Offset,
    radius: Float,
) {
    val half = 9.dp.toPx()
    val base = centre.y + radius - 4.dp.toPx()
    drawPath(
        Path().apply {
            moveTo(centre.x - half, base)
            quadraticTo(centre.x - half * 0.3f, base + half * 0.7f, centre.x, centre.y + radius + TIP.toPx())
            quadraticTo(centre.x + half * 0.3f, base + half * 0.7f, centre.x + half, base)
            close()
        },
        color,
    )
}

/** Fills [box] with the middle of the photo. */
private fun DrawScope.crop(
    photo: ImageBitmap,
    box: Rect,
) {
    val side = minOf(photo.width, photo.height)
    drawImage(
        photo,
        srcOffset = IntOffset((photo.width - side) / 2, (photo.height - side) / 2),
        srcSize = IntSize(side, side),
        dstOffset = IntOffset(box.left.toInt(), box.top.toInt()),
        dstSize = IntSize(ceil(box.width).toInt(), ceil(box.height).toInt()),
    )
}

private val FACE = 54.dp
private val TAG = 20.dp
private val TIP = 7.dp

/** The light under the tip; the tip itself is above the middle of it. */
internal val GROUND = 10.dp
private const val PHOTO_PX = 240
