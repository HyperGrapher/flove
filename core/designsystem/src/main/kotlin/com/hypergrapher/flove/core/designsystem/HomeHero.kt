package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * The hero of Home (mockup `04-home.html`): the lake art to the edges and under the status bar, then the greeting,
 * both of us, the one big number and what to do next. The parts rise in one after the other while the art settles;
 * on scroll the art moves at 40% of the page and the faces a little slower than the text, so the page has depth.
 *
 * [number] counts up once, and the whole entrance plays once: coming back to the page shows it at rest (review design
 * polish M2). [onNumber] makes the number a button. [scroll] is the page's offset in pixels, read while drawing only.
 */
@Composable
fun HomeHero(
    greeting: String,
    number: Int?,
    numberLabel: String,
    faces: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    scroll: () -> Int = { 0 },
    onNumber: (() -> Unit)? = null,
    menu: @Composable () -> Unit = {},
    pills: (@Composable () -> Unit)? = null,
    next: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    val animate = rememberAnimationsEnabled()
    var entered by rememberSaveable { mutableStateOf(false) }
    val still = remember { !animate || entered }
    LaunchedEffect(Unit) { entered = true }
    Box(modifier.fillMaxWidth().clipToBounds()) {
        HeroArt(scroll, still, Modifier.matchParentSize())
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = spacing.screen)
                .padding(top = spacing.s1, bottom = spacing.s8),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = MenuHeight).heroIn(0, still),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    greeting,
                    Modifier.weight(1f).semantics { heading() },
                    style = FloveTheme.type.heading,
                    color = c.text,
                )
                menu()
            }
            Box(
                Modifier
                    .padding(top = spacing.s3)
                    .graphicsLayer { translationY = if (animate) scroll() * FACES_DEPTH else 0f }
                    .heroIn(1, still),
            ) { faces() }
            HeroNumber(
                number,
                numberLabel,
                Modifier
                    .padding(top = spacing.s3)
                    .heroIn(2, still)
                    .then(
                        if (onNumber !=
                            null
                        ) {
                            Modifier.clickable(role = Role.Button, onClick = onNumber)
                        } else {
                            Modifier
                        },
                    ),
            )
            if (detail != null) {
                Text(
                    detail,
                    Modifier.padding(top = spacing.s1).heroIn(3, still),
                    style = FloveTheme.type.small,
                    color = c.text2,
                    textAlign = TextAlign.Center,
                )
            }
            if (pills != null) Box(Modifier.padding(top = spacing.s3).heroIn(3, still)) { pills() }
            if (next != null) {
                Column(
                    Modifier.padding(top = spacing.s5).heroIn(4, still),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing.s2),
                    content = next,
                )
            }
        }
    }
}

/** "412" large with its words under it, read out as one line. Without a number the words stand alone, as a title. */
@Composable
private fun HeroNumber(
    number: Int?,
    label: String,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    if (number == null) {
        Text(label, modifier, style = FloveTheme.type.hero, color = c.text, textAlign = TextAlign.Center)
        return
    }
    val shown = rememberCountUp(number)
    val said = "$number $label"
    Column(
        modifier.clearAndSetSemantics { contentDescription = said },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GradientText(
            shown.toString(),
            style = FloveTheme.type.heroNumber,
            brush = Brush.verticalGradient(listOf(c.text, c.blush, c.roseIcon)),
        )
        Text(label, style = FloveTheme.type.section, color = c.text, textAlign = TextAlign.Center)
    }
}

/** The art with its scrim: dark behind the status bar and the text, open at the horizon, then the page. */
@Composable
private fun HeroArt(
    scroll: () -> Int,
    still: Boolean,
    modifier: Modifier = Modifier,
) {
    val bg = FloveTheme.colors.bg
    val animate = rememberAnimationsEnabled()
    val settle = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (settle.value < 1f) settle.animateTo(1f, tween(ART_SETTLE, easing = FloveMotion.easeOut))
    }
    val picture = rememberHeroPicture()
    Box(modifier) {
        // until the picture is decoded, only the scrim colour stands here
        if (picture != null) {
            Image(
                picture,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(HERO_FOCUS, 1f),
                modifier =
                    Modifier.matchParentSize().graphicsLayer {
                        alpha = settle.value
                        val zoom = 1f + ART_ZOOM * (1f - settle.value)
                        scaleX = zoom
                        scaleY = zoom
                        // review M19 L14: with animations off the art scrolls with the page
                        translationY = if (animate) scroll() * ART_DEPTH else 0f
                    },
            )
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to bg.copy(alpha = 0.55f),
                    0.2f to bg.copy(alpha = 0.18f),
                    0.45f to bg.copy(alpha = 0.40f),
                    0.72f to bg.copy(alpha = 0.40f),
                    0.9f to bg.copy(alpha = 0.72f),
                    1f to bg,
                ),
            ),
        )
    }
}

/** Fades and rises a part of the hero in, each a little after the one above it. No overshoot: this one is calm. */
private fun Modifier.heroIn(
    index: Int,
    still: Boolean,
): Modifier =
    composed {
        val progress = remember { Animatable(if (still) 1f else 0f) }
        LaunchedEffect(Unit) {
            if (progress.value < 1f) progress.animateTo(1f, tween(HERO_IN, HERO_WAIT * index, FloveMotion.standard))
        }
        graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * 16.dp.toPx()
        }
    }

/**
 * Keeps the clock and the signal bars readable once a page that starts under the status bar has scrolled: a shade of
 * the page colour that comes in over the first [SHADE_AFTER] pixels. Put it over the scrolling column.
 */
@Composable
fun StatusBarShade(
    scroll: () -> Int,
    modifier: Modifier = Modifier,
) {
    val bg = FloveTheme.colors.bg
    Box(
        modifier
            .fillMaxWidth()
            .windowInsetsTopHeight(WindowInsets.statusBars)
            .graphicsLayer { alpha = (scroll() / SHADE_AFTER).coerceIn(0f, 1f) }
            .background(bg.copy(alpha = 0.92f)),
    )
}

private const val HERO_FOCUS = -0.12f
private const val ART_DEPTH = 0.4f
private const val FACES_DEPTH = 0.12f
private const val ART_ZOOM = 0.08f
private const val ART_SETTLE = 1400
private const val HERO_IN = 600
private const val HERO_WAIT = 90
private const val SHADE_AFTER = 240f
private val MenuHeight = 48.dp
