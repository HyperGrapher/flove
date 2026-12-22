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
    /** The days together on the Home hero, the one number of the page. */
    val heroNumber: TextStyle = style(68, 70, FontWeight.ExtraBold, -0.04),
    val pill: TextStyle = style(12.5, 16, FontWeight.SemiBold, 0.0),
    val chip: TextStyle = style(13.5, 18, FontWeight.SemiBold, 0.0),
    val badge: TextStyle = style(10.5, 12, FontWeight.ExtraBold, 0.0),
    val mood: TextStyle = style(11, 14, FontWeight.SemiBold, 0.0),
    /** The number inside the result ring of a round (mockup `.sring .mid b`). */
    val score: TextStyle = style(44, 46, FontWeight.ExtraBold, -0.03),
    /** The title of a game type's page (mockup `.ihero h1`). */
    val gameTitle: TextStyle = style(30, 36, FontWeight.ExtraBold, -0.025),
    /** The question on a prompt card (mockup `.pcard .q`). */
    val prompt: TextStyle = style(22, 28, FontWeight.ExtraBold, -0.015),
    /** Big words on a two-way tile and on the front of a reveal card. */
    val option: TextStyle = style(20, 25, FontWeight.ExtraBold, -0.01),
    /** Names on cards: a game type, a deck page. */
    val cardTitle: TextStyle = style(18, 23, FontWeight.ExtraBold, -0.01),
    /** Names on small cards and rows: a deck, a round, an answer. */
    val cardName: TextStyle = style(15, 20, FontWeight.ExtraBold, 0.0),
    /** The deepest small print: "Light" and "Deep" under the depth bar. */
    val tiny: TextStyle = style(10, 13, FontWeight.Bold, 0.04),
) {
    companion object {
        /** Styles for screens narrower than 380 dp or shorter than 700 dp. */
        fun compact() =
            FloveTypography(
                heroNumber = style(56, 58, FontWeight.ExtraBold, -0.04),
                hero = style(30, 35, FontWeight.ExtraBold, -0.025),
                title = style(22, 28, FontWeight.ExtraBold, -0.02),
                gameTitle = style(26, 31, FontWeight.ExtraBold, -0.025),
                prompt = style(20, 26, FontWeight.ExtraBold, -0.015),
                option = style(18, 23, FontWeight.ExtraBold, -0.01),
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
