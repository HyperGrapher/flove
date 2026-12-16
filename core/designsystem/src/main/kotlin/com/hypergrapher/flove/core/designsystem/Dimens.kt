package com.hypergrapher.flove.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Spacing scale (docs/design/03-design-system.md §4). */
@Immutable
data class FloveSpacing(
    val s1: Dp = 4.dp,
    val s2: Dp = 8.dp,
    val s3: Dp = 12.dp,
    val s4: Dp = 16.dp,
    val s5: Dp = 20.dp,
    val s6: Dp = 24.dp,
    val s8: Dp = 32.dp,
    val s10: Dp = 40.dp,
)

@Immutable
data class FloveRadii(
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 20.dp,
    val x2l: Dp = 28.dp,
)

val LocalFloveSpacing = staticCompositionLocalOf { FloveSpacing() }
val LocalFloveRadii = staticCompositionLocalOf { FloveRadii() }
