package com.hypergrapher.flove.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colour tokens from docs/design/03-design-system.md §2. Feature code never writes a raw colour. */
@Immutable
data class FloveColors(
    val bg: Color = Color(0xFF0B0A10),
    val bg2: Color = Color(0xFF111018),
    val surface: Color = Color(0xFF17151F),
    val card: Color = Color(0xFF1C1A26),
    val card2: Color = Color(0xFF25222F),
    val line: Color = Color.White.copy(alpha = 0.08f),
    val line2: Color = Color.White.copy(alpha = 0.14f),
    val scrim: Color = Color(0xFF08070E).copy(alpha = 0.72f),
    val text: Color = Color(0xFFFCFCF7),
    val text2: Color = Color(0xFFBDBACB),
    val text3: Color = Color(0xFF8F8CA0),
    val rose: Color = Color(0xFFE8457A),
    val rosePress: Color = Color(0xFFB8345A),
    val roseSoft: Color = Color(0xFFE8457A).copy(alpha = 0.14f),
    val roseLine: Color = Color(0xFFE8457A).copy(alpha = 0.40f),
    /** Tint of the selected tab icon (`#FF9BBE` in the mockups). */
    val roseIcon: Color = Color(0xFFFF9BBE),
    val violet: Color = Color(0xFF8B5CF6),
    val violet2: Color = Color(0xFFA78BFA),
    val violetSoft: Color = Color(0xFF8B5CF6).copy(alpha = 0.16f),
    val violetLine: Color = Color(0xFFA78BFA).copy(alpha = 0.38f),
    val blush: Color = Color(0xFFFFD0E6),
    val peach: Color = Color(0xFFFF9A76),
    val mint: Color = Color(0xFF34D399),
    val amber: Color = Color(0xFFFBBF24),
    val sky: Color = Color(0xFF60A5FA),
    /** Song of the moment (M21A). */
    val teal: Color = Color(0xFF2DD4BF),
    val error: Color = Color(0xFFF87171),
    val errorSoft: Color = Color(0xFFF87171).copy(alpha = 0.14f),
    /** Hairline white used for subtle fills (ghost buttons, icon buttons): white at 8%. */
    val fillSoft: Color = Color.White.copy(alpha = 0.08f),
    val fillFaint: Color = Color.White.copy(alpha = 0.06f),
    /** Text on gradient and accent fills. */
    val onAccent: Color = Color.White,
    /** Light rose and violet used for text on the soft button fills. */
    val roseText: Color = Color(0xFFFFB3CC),
    val violetText: Color = Color(0xFFD6C8FF),
    /** Small text in an accent colour on a card that carries light. */
    val amberText: Color = Color(0xFFFDE29A),
    val pinkText: Color = Color(0xFFFBCFE8),
    val peachText: Color = Color(0xFFFFC7B0),
    val mintText: Color = Color(0xFFA7F3D0),
    val indigoText: Color = Color(0xFFC7D2FE),
    /** The base under a hero's light, and the two dark papers of face-down cards. */
    val heroBase: Color = Color(0xFF1A1424),
    val nightViolet: Color = Color(0xFF2A2140),
    val nightRose: Color = Color(0xFF3A1A2A),
    /** Tonight only: the evening accent (docs/design/03-design-system.md, the night palette). */
    val indigo: Color = Color(0xFF818CF8),
    val indigoSoft: Color = Color(0xFF818CF8).copy(alpha = 0.16f),
)

val LocalFloveColors = staticCompositionLocalOf { FloveColors() }
