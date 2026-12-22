package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Glow
import com.hypergrapher.flove.core.designsystem.mix

/** Which part of the background carries text, so it gets the dark gradient. */
enum class ArtScrim { Bottom, Start }

/** Where the light of the placeholder comes from. */
enum class ArtGlow { Top, TopEnd, Hero }

private const val SCRIM_ALPHA = 0.85f

/**
 * The background image of an Explore or game card (docs/design/13-explore-games.md §12). [key] is the file name from
 * `art/README.md` without `bg-` (`type-know-me`). An image gets a scrim under the text. Until the file exists this
 * draws a placeholder in [color]: soft light on the card colour and a few faint stars, dark enough for text as it is.
 * Fill the card with it (`Modifier.matchParentSize()`) and put the content on top.
 */
@Composable
fun ArtBackground(
    key: String?,
    color: Color,
    modifier: Modifier = Modifier,
    scrim: ArtScrim = ArtScrim.Bottom,
    glow: ArtGlow = ArtGlow.Top,
    fallbackKey: String? = null,
) {
    val c = FloveTheme.colors
    val image = artImages[key] ?: artImages[fallbackKey]
    if (image == null) {
        val base = if (glow == ArtGlow.Hero) GameColors.heroBase else c.card
        val glows =
            when (glow) {
                ArtGlow.Top -> {
                    listOf(Glow(color.copy(alpha = 0.26f), 0.5f, 0f, 1.2f, 0.7f))
                }

                ArtGlow.TopEnd -> {
                    listOf(
                        Glow(color.copy(alpha = 0.18f), 1f, 0f, 1f, 0.8f, 0.65f),
                        Glow(color.copy(alpha = 0.06f), 0f, 1f, 0.8f, 0.8f),
                    )
                }

                ArtGlow.Hero -> {
                    listOf(
                        Glow(c.amber.copy(alpha = 0.30f), 1f, 0f, 1.2f, 1f, 0.55f),
                        Glow(color.copy(alpha = 0.35f), 0f, 1f, 0.9f, 0.9f, 0.6f),
                    )
                }
            }
        Box(modifier.background(base).drawBehind { glows.forEach { drawRect(it) } }.drawBehind { stars(color) })
        return
    }
    val dark = c.bg.copy(alpha = SCRIM_ALPHA)
    val clear = c.bg.copy(alpha = 0f)
    val shade =
        when (scrim) {
            ArtScrim.Bottom -> Brush.verticalGradient(0.2f to clear, 0.65f to dark, 1f to dark)
            ArtScrim.Start -> Brush.horizontalGradient(0f to dark, 0.5f to dark, 1f to clear)
        }
    Box(modifier.background(c.card)) {
        Image(
            painterResource(image),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            alignment = if (scrim == ArtScrim.Bottom) Alignment.TopCenter else Alignment.CenterEnd,
        )
        Box(Modifier.fillMaxSize().background(shade))
    }
}

/** True when [key] has a real image, so the caller can leave out the code-drawn mark. */
fun hasArt(key: String?): Boolean = key in artImages

// Fixed places as fractions, so the field looks the same in every frame and screenshot.
private val Stars =
    listOf(
        Triple(0.08f, 0.12f, 1.0f),
        Triple(0.33f, 0.08f, 0.7f),
        Triple(0.68f, 0.06f, 0.6f),
        Triple(0.80f, 0.27f, 1.0f),
        Triple(0.92f, 0.13f, 0.7f),
        Triple(0.15f, 0.22f, 0.6f),
        Triple(0.72f, 0.18f, 0.5f),
        Triple(0.57f, 0.03f, 0.5f),
    )

internal fun DrawScope.stars(color: Color) {
    Stars.forEach { (x, y, s) ->
        drawCircle(
            color.mix(0.4f, Color.White).copy(alpha = 0.28f * s),
            1.3.dp.toPx() * s,
            Offset(
                size.width * x,
                size.height * y,
            ),
        )
    }
}
