package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Immutable

/** Durations and easing from docs/design/03-design-system.md §6. */
@Immutable
object FloveMotion {
    const val FAST = 120
    const val MEDIUM = 240
    const val SLOW = 400
    const val STAGGER = 40
    const val STAGGER_ITEMS = 6
    val standard = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
}
