package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp

/** Which part of the lake art a [LakeCard] shows: where its middle is, -1 to 1, and how close it is. */
enum class LakeView(
    internal val x: Float,
    internal val y: Float,
    internal val zoom: Float,
) {
    /** The violet sky at the end side, close. Text stands at the start. */
    Sky(0.9f, -0.35f, 2.4f),

    /** The horizon with its light. Text stands in the middle. */
    Horizon(0.1f, 0.75f, 2.1f),
}

private const val SETTLE = 1400
private const val SETTLE_ZOOM = 0.12f
private const val DEPTH = 0.06f
private const val ART_ALPHA = 0.5f
private const val TINT = 0.30f
private const val SHADE_START = 0.55f
private const val SHADE_MIDDLE = 0.25f
private const val SHADE_END = 0f

/**
 * A card with a close, half see-through detail of the Home hero's lake over its own violet light: it belongs to the
 * hero without repeating it. The art
 * comes to rest when the card appears and moves a little slower than the card while the page scrolls.
 */
@Composable
fun LakeCard(
    modifier: Modifier = Modifier,
    view: LakeView = LakeView.Sky,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.x2l)
    val animate = rememberAnimationsEnabled()
    // review design polish M2: the art settles once, not on every return to the page
    var entered by rememberSaveable { mutableStateOf(false) }
    val settle = remember { Animatable(if (!animate || entered) 1f else 0f) }
    LaunchedEffect(Unit) {
        entered = true
        if (settle.value < 1f) settle.animateTo(1f, tween(SETTLE, easing = FloveMotion.easeOut))
    }
    val picture = rememberHeroPicture()
    val top = remember { mutableFloatStateOf(0f) }
    val tint = Brush.linearGradient(listOf(c.rose.copy(alpha = TINT / 2), c.violet.copy(alpha = TINT)))
    Box(
        modifier
            .then(if (onClick != null) Modifier.cardClick(onClick) else Modifier)
            .onGloballyPositioned { top.floatValue = it.positionInWindow().y }
            .clip(shape)
            .background(c.card)
            .background(tint)
            .border(1.dp, c.violetLine, shape),
        propagateMinConstraints = true,
    ) {
        if (picture != null) {
            Image(
                picture,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(view.x, view.y),
                modifier =
                    Modifier.matchParentSize().graphicsLayer {
                        // review M19 M1: one picture, so its alpha needs no buffer of its own for every frame
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = ART_ALPHA
                        val zoom = view.zoom + SETTLE_ZOOM * (1f - settle.value)
                        transformOrigin = TransformOrigin((view.x + 1f) / 2, (view.y + 1f) / 2)
                        scaleX = zoom
                        scaleY = zoom
                        // never further than the zoom hides the edge of the picture
                        val edge = minOf(transformOrigin.pivotFractionY, 1f - transformOrigin.pivotFractionY)
                        val room = size.height * (view.zoom - 1f) * edge
                        // review M19 L14: with animations off the picture doesn't follow the scroll
                        translationY =
                            if (animate) (-(top.floatValue - size.height) * DEPTH).coerceIn(-room, room) else 0f
                    },
            )
        }
        val shade =
            when (view) {
                LakeView.Sky -> {
                    Brush.horizontalGradient(
                        0f to c.bg.copy(alpha = SHADE_START),
                        0.5f to c.bg.copy(alpha = SHADE_MIDDLE),
                        1f to c.bg.copy(alpha = SHADE_END),
                    )
                }

                LakeView.Horizon -> {
                    Brush.verticalGradient(
                        0f to c.bg.copy(alpha = SHADE_END),
                        0.5f to c.bg.copy(alpha = SHADE_MIDDLE),
                        1f to c.bg.copy(alpha = SHADE_START),
                    )
                }
            }
        Box(Modifier.matchParentSize().background(shade))
        Box(Modifier.padding(FloveTheme.spacing.s5), content = content)
    }
}
