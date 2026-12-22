package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.model.games.GameType

/** One colour per game type (docs/design/13-explore-games.md §4). */
val GameType.color: Color
    get() =
        when (this) {
            GameType.KnowMe -> Color(0xFFA78BFA)
            GameType.ThisOrThat -> Color(0xFFFBBF24)
            GameType.MostLikely -> Color(0xFFF472B6)
            GameType.DeepTalk -> Color(0xFFE8457A)
            GameType.SamePage -> Color(0xFF22D3EE)
            GameType.WishList -> Color(0xFF34D399)
            GameType.GrowTogether -> Color(0xFFFF9A76)
        }

val GameType.icon: ImageVector
    get() =
        when (this) {
            GameType.KnowMe -> FloveIcons.Brain
            GameType.ThisOrThat -> FloveIcons.Split
            GameType.MostLikely -> FloveIcons.Users
            GameType.DeepTalk -> FloveIcons.MessagesSquare
            GameType.SamePage -> FloveIcons.Compass
            GameType.WishList -> FloveIcons.Sparkles
            GameType.GrowTogether -> FloveIcons.Sprout
        }

/** Where a type sits between light (0) and deep (1), for the [DepthBar] on its card. */
val GameType.depthRange: ClosedFloatingPointRange<Float>
    get() =
        when (this) {
            GameType.KnowMe -> 0.08f..0.60f
            GameType.ThisOrThat -> 0.02f..0.38f
            GameType.MostLikely -> 0.02f..0.30f
            GameType.DeepTalk -> 0.22f..0.98f
            GameType.SamePage -> 0.28f..0.72f
            GameType.WishList -> 0.30f..0.70f
            GameType.GrowTogether -> 0.48f..0.96f
        }

/** The CSS `color-mix(in srgb, this share, other)` of the mockups. */
internal fun Color.mix(
    share: Float,
    other: Color,
): Color = lerp(other, this, share)

/** Colours only the games use. Feature code reads them through these names, never as raw values. */
@Immutable
object GameColors {
    val envelopeViolet = Color(0xFF2A2140)
    val envelopeRose = Color(0xFF3A1A2A)
    val heroBase = Color(0xFF1A1424)
    val amberText = Color(0xFFFDE29A)
    val pinkText = Color(0xFFFBCFE8)
    val peachText = Color(0xFFFFC7B0)
    val totLight = Color(0xFFFFF2C7)
    val ink = Color(0xFF0B0A10)
}

/** Durations and curves of the game moments (docs/design/13-explore-games.md §11). */
@Immutable
object GameMotion {
    const val FLIP = 850
    const val CARD_FLIP_IN = 700
    const val CARD_IN = 550
    const val HEARTS = 1300
    const val STARS = 1100
    const val CONFETTI = 1600
    const val COUNT = 1200
    const val RING = 1600
    const val BAR = 1200
    const val ORBIT = 8000
    const val LIVE_PULSE = 1800
    const val CARD_STAGGER = 60

    /** A quick rise with a small overshoot: `cubic-bezier(.34,1.56,.64,1)`. */
    val spring: Easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    val easeOut: Easing = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)
    val particle: Easing = CubicBezierEasing(0.15f, 0.7f, 0.3f, 1f)
}

/**
 * The value at [progress] (0..1) between CSS-style key frames; [easing] applies to each step between two frames, as in
 * CSS. Frames are `at to value`, in order.
 */
internal fun keyframe(
    progress: Float,
    easing: Easing,
    vararg frames: Pair<Float, Float>,
): Float {
    val after = frames.indexOfFirst { it.first >= progress }
    return when {
        after == -1 -> {
            frames.last().second
        }

        after == 0 -> {
            frames.first().second
        }

        else -> {
            val (from, start) = frames[after - 1]
            val (to, end) = frames[after]
            val t = if (to == from) 1f else (progress - from) / (to - from)
            start + (end - start) * easing.transform(t.coerceIn(0f, 1f))
        }
    }
}

internal val Standard: Easing = FloveMotion.standard
internal val Linear: Easing = LinearEasing
