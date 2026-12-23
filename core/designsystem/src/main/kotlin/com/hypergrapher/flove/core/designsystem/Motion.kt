package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.Immutable

/** Durations and easing from docs/design/03-design-system.md §6. */
@Immutable
object FloveMotion {
    const val FAST = 120
    const val MEDIUM = 240
    const val SLOW = 400

    /** The envelope's flap and letter rising out, one second and a bit so the reveal reads as a moment. */
    const val ENVELOPE = 1000

    /** A card that rises into place, and the wait before the next one. */
    const val CARD_IN = 550
    const val CARD_STAGGER = 60

    /** A number that counts up and a bar that fills, once. */
    const val COUNT = 1200
    const val BAR = 1200

    /** The ring a live dot or a heart sends out. */
    const val PULSE = 1800

    /** One slow breath of a drawn scene. */
    const val SCENE = 4000

    /** The hand of question cards fanning open, and one of its cards turning over. */
    const val DECK = 700
    const val STAGGER = 40
    const val STAGGER_ITEMS = 6
    val standard = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

    /** A quick rise with a small overshoot: `cubic-bezier(.34,1.56,.64,1)`. */
    val spring: Easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    val easeOut: Easing = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)
}
