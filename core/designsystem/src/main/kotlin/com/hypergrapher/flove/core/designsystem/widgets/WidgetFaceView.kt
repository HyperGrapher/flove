package com.hypergrapher.flove.core.designsystem.widgets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.R
import com.hypergrapher.flove.core.model.widget.WidgetStyle

/** A widget as it looks on the home screen, for the style picker and the Widgets page. The modifier gives the size. */
@Composable
fun WidgetFaceView(
    face: WidgetFace,
    style: WidgetStyle,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val colors = FloveTheme.colors
    val ink = remember(measurer, colors) { WidgetInk(measurer, colors) }
    Canvas(
        modifier.semantics {
            contentDescription = face.spoken
            role = Role.Image
        },
    ) {
        with(ink) {
            backdrop(style, face, WidgetSpec.CORNER.toPx())
            edge(WidgetSpec.CORNER.toPx())
            content(style, face)
            when (face) {
                is WidgetFace.Days -> {
                    val (right, top) = WidgetSpec.badge(size.width.toDp())
                    corner(right, top, WidgetSpec.BADGE) { badge(style) }
                }

                is WidgetFace.Feeling -> {
                    atEnd(WidgetSpec.HEART_END, WidgetSpec.heart(size.height.toDp())) {
                        heartButton(style, face.heart)
                    }
                }

                is WidgetFace.Questions -> {
                    atEnd(WidgetSpec.CHEVRON_END, WidgetSpec.CHEVRON) { chevron(style) }
                }

                is WidgetFace.Invite -> {
                    if (WidgetSpec.wide(size.width, size.height)) {
                        atEnd(WidgetSpec.CHEVRON_END, WidgetSpec.CHEVRON) { chevron(style) }
                    }
                }

                is WidgetFace.Countdown -> {
                    Unit
                }
            }
        }
    }
}

private fun DrawScope.corner(
    right: Dp,
    top: Dp,
    side: Dp,
    draw: DrawScope.() -> Unit,
) = inset(
    size.width - right.toPx() - side.toPx(),
    top.toPx(),
    right.toPx(),
    size.height - top.toPx() - side.toPx(),
    draw,
)

private fun DrawScope.atEnd(
    end: Dp,
    side: Dp,
    draw: DrawScope.() -> Unit,
) = corner(end, (size.height.toDp() - side) / 2, side, draw)

/** A square in one style with its heart, to choose it by. */
@Composable
fun WidgetSwatch(
    style: WidgetStyle,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val colors = FloveTheme.colors
    val ink = remember(measurer, colors) { WidgetInk(measurer, colors) }
    val corner = FloveTheme.radii.lg
    Canvas(modifier.size(WidgetSpec.SWATCH)) {
        with(ink) {
            backdrop(style, null, corner.toPx())
            edge(corner.toPx())
            inset(size.minDimension * SWATCH_INSET) { heartButton(style, HeartState.Ready) }
        }
    }
}

private const val SWATCH_INSET = 0.2f

/** A piece of home screen: the wallpaper a widget is shown on. */
@Composable
fun WidgetStage(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(FloveTheme.radii.card)
    Box(
        modifier.fillMaxWidth().clip(shape).border(1.dp, FloveTheme.colors.line2, shape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(R.drawable.home_hero_bg),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            alignment = Alignment.BottomCenter,
            contentScale = ContentScale.Crop,
        )
        content()
    }
}
