package com.hypergrapher.flove.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration

private const val COMPACT_WIDTH_DP = 380
private const val COMPACT_HEIGHT_DP = 700

/** Small phones (the Galaxy S7 Edge is 360 x 640 dp) get tighter padding and type, see §8. */
@Immutable
data class FloveWindowClass(
    val compact: Boolean,
)

/** Compact when the width is under 380 dp or the height under 700 dp. */
fun windowClassFor(
    widthDp: Int,
    heightDp: Int,
): FloveWindowClass = FloveWindowClass(compact = widthDp < COMPACT_WIDTH_DP || heightDp < COMPACT_HEIGHT_DP)

val LocalWindowClass = compositionLocalOf { FloveWindowClass(compact = false) }

@Composable
internal fun currentWindowClass(): FloveWindowClass {
    val config = LocalConfiguration.current
    return windowClassFor(config.screenWidthDp, config.screenHeightDp)
}
