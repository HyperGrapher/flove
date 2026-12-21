package com.hypergrapher.flove.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.hypergrapher.flove.core.designsystem.R

/** Plus Jakarta Sans (SIL OFL), static instances bundled in `res/font`. Covers German and Turkish letters. */
val FloveFontFamily: FontFamily =
    FontFamily(
        Font(R.font.plus_jakarta_sans_400, FontWeight.Normal),
        Font(R.font.plus_jakarta_sans_500, FontWeight.Medium),
        Font(R.font.plus_jakarta_sans_600, FontWeight.SemiBold),
        Font(R.font.plus_jakarta_sans_700, FontWeight.Bold),
        Font(R.font.plus_jakarta_sans_800, FontWeight.ExtraBold),
    )

/** Text styles from docs/design/03-design-system.md §3. Compact screens shrink `hero` and `title` (§8). */
@Immutable
data class FloveTypography(
    val hero: TextStyle = style(34, 39, FontWeight.ExtraBold, -0.025),
    val title: TextStyle = style(24, 30, FontWeight.ExtraBold, -0.02),
    val heading: TextStyle = style(20, 26, FontWeight.Bold, -0.01),
    val section: TextStyle = style(17, 24, FontWeight.Bold, 0.0),
    val body: TextStyle = style(15, 23, FontWeight.Normal, 0.0),
    /** A letter's text and other long reading (M12): larger than body, with air between lines. */
    val reading: TextStyle = style(17, 28, FontWeight.Normal, 0.0),
    val label: TextStyle = style(15, 20, FontWeight.SemiBold, 0.0),
    val small: TextStyle = style(13, 19, FontWeight.Normal, 0.0),
    val caption: TextStyle = style(12, 17, FontWeight.Normal, 0.0),
    val eyebrow: TextStyle = style(11, 14, FontWeight.Bold, 0.12),
    val tabLabel: TextStyle = style(10.5, 14, FontWeight.Bold, 0.0),
    /** Big counters (streak, days together). */
    val number: TextStyle = style(38, 44, FontWeight.ExtraBold, -0.02),
    val numberSmall: TextStyle = style(30, 36, FontWeight.ExtraBold, -0.02),
    val pill: TextStyle = style(12.5, 16, FontWeight.SemiBold, 0.0),
    val chip: TextStyle = style(13.5, 18, FontWeight.SemiBold, 0.0),
    val badge: TextStyle = style(10.5, 12, FontWeight.ExtraBold, 0.0),
    val mood: TextStyle = style(11, 14, FontWeight.SemiBold, 0.0),
) {
    companion object {
        /** Styles for screens narrower than 380 dp or shorter than 700 dp. */
        fun compact() =
            FloveTypography(
                hero = style(30, 35, FontWeight.ExtraBold, -0.025),
                title = style(22, 28, FontWeight.ExtraBold, -0.02),
            )
    }
}

internal fun style(
    size: Number,
    line: Number,
    weight: FontWeight,
    spacingEm: Double,
) = TextStyle(
    fontFamily = FloveFontFamily,
    fontSize = size.toDouble().sp,
    lineHeight = line.toDouble().sp,
    fontWeight = weight,
    letterSpacing = (size.toDouble() * spacingEm).sp,
)

val LocalFloveTypography = staticCompositionLocalOf { FloveTypography() }
