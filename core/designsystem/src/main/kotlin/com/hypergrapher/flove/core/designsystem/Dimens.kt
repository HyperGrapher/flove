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
    /** Side padding of a screen: 20 dp, or 16 dp on compact screens. */
    val screen: Dp = 20.dp,
) {
    companion object {
        fun compact() = FloveSpacing(screen = 16.dp)
    }
}

@Immutable
data class FloveRadii(
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 20.dp,
    val x2l: Dp = 28.dp,
    /** Icon tiles. */
    val tile: Dp = 14.dp,
    /** Pills, buttons, avatars. */
    val full: Dp = 50.dp,
)

val LocalFloveSpacing = staticCompositionLocalOf { FloveSpacing() }
val LocalFloveRadii = staticCompositionLocalOf { FloveRadii() }

/** Fixed sizes for large art and step markers (M09 Tonight). */
@Immutable
data class FloveSizes(
    /** The moon art at the top of Tonight. */
    val art: Dp = 112.dp,
    /** The numbered step markers on Tonight. */
    val stepMark: Dp = 26.dp,
)

val LocalFloveSizes = staticCompositionLocalOf { FloveSizes() }
