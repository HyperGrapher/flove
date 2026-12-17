package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** App icon with the rose glow, and the lowercase wordmark under it (mockup 01-welcome). */
@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
    iconSize: Dp = 72.dp,
    wordmark: Boolean = true,
) {
    val shape = RoundedCornerShape(iconSize * ICON_CORNER_RATIO)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painter = painterResource(R.drawable.flove_icon),
            contentDescription = null,
            modifier =
                Modifier
                    .size(iconSize)
                    .floveGlow(FloveTheme.colors.rose, shape)
                    .clip(shape),
        )
        if (wordmark) {
            Text(
                text = "flove",
                style = FloveTheme.type.hero.copy(fontSize = WORDMARK_SIZE.sp, lineHeight = WORDMARK_LINE.sp),
                color = FloveTheme.colors.text,
                modifier = Modifier.padding(top = FloveTheme.spacing.s3),
            )
        }
    }
}

/** Full-bleed hero art under a `night` scrim that melts into the background from 40% down (Welcome). */
@Composable
fun HeroBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val bg = FloveTheme.colors.bg
    Box(modifier.background(bg)) {
        Image(
            painter = painterResource(R.drawable.home_hero_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = BiasAlignment(HERO_FOCUS_BIAS, 0f),
            modifier = Modifier.matchParentSize(),
        )
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to bg.copy(alpha = 0.1f),
                        0.4f to bg.copy(alpha = 0.15f),
                        0.66f to bg.copy(alpha = 0.92f),
                        1f to bg,
                    ),
                ),
        )
        content()
    }
}

/** Pager dots: the selected one stretches into a rose pill. */
@Composable
fun PagerDots(
    count: Int,
    selected: Int,
    modifier: Modifier = Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1 * 1.5f)) {
        repeat(count) { index ->
            val on = index == selected
            val width by animateDpAsState(if (on) DOT_ON_WIDTH else DOT_SIZE, tween(FloveMotion.FAST), label = "dot")
            Box(
                Modifier
                    .height(DOT_SIZE)
                    .width(width)
                    .clip(CircleShape)
                    .background(if (on) FloveTheme.colors.rose else Color.White.copy(alpha = DOT_OFF_ALPHA)),
            )
        }
    }
}

private const val ICON_CORNER_RATIO = 0.29f
private const val WORDMARK_SIZE = 40
private const val WORDMARK_LINE = 44
private const val HERO_FOCUS_BIAS = -0.16f
private const val DOT_OFF_ALPHA = 0.25f
private val DOT_SIZE = 6.dp
private val DOT_ON_WIDTH = 22.dp

/** The four-colour Google "G" (brand colours are fixed by Google's guidelines, so they are not theme tokens). */
val GoogleGIcon: ImageVector by lazy {
    ImageVector
        .Builder("GoogleG", 20.dp, 20.dp, 48f, 48f)
        .addPath(
            addPathNodes(
                "M43.6 20.5H42V20H24v8h11.3C33.7 32.7 29.2 36 24 36c-6.6 0-12-5.4-12-12s5.4-12 12-12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 12.9 4 4 12.9 4 24s8.9 20 20 20 20-8.9 20-20c0-1.3-.1-2.4-.4-3.5z",
            ),
            fill = SolidColor(Color(0xFFFFC107)),
        ).addPath(
            addPathNodes(
                "M6.3 14.7l6.6 4.8C14.7 15.1 19 12 24 12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 16.3 4 9.7 8.3 6.3 14.7z",
            ),
            fill = SolidColor(Color(0xFFFF3D00)),
        ).addPath(
            addPathNodes(
                "M24 44c5.2 0 9.9-2 13.4-5.2l-6.2-5.2C29.2 35.1 26.7 36 24 36c-5.2 0-9.6-3.3-11.3-7.9l-6.5 5C9.5 39.6 16.2 44 24 44z",
            ),
            fill = SolidColor(Color(0xFF4CAF50)),
        ).addPath(
            addPathNodes(
                "M43.6 20.5H42V20H24v8h11.3c-.8 2.2-2.2 4.2-4.1 5.6l6.2 5.2C37 39.2 44 34 44 24c0-1.3-.1-2.4-.4-3.5z",
            ),
            fill = SolidColor(Color(0xFF1976D2)),
        ).build()
}

/** The soft decorative art on the right of a card (home-game-card-asset-1..3), 1 to 3. */
@Composable
fun CardAsset(
    index: Int,
    modifier: Modifier = Modifier,
) {
    val res =
        when (index) {
            2 -> R.drawable.card_asset_2
            3 -> R.drawable.card_asset_3
            else -> R.drawable.card_asset_1
        }
    Image(painterResource(res), contentDescription = null, modifier = modifier, contentScale = ContentScale.Fit)
}
