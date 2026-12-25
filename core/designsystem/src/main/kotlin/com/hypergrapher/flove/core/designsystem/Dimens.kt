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
    /** Cards and tiles that carry light (Explore, Home, Us). */
    val card: Dp = 22.dp,
    /** Wide cards with their own actions. */
    val cardLarge: Dp = 24.dp,
    /** Panels that hold a chart or a whole choice. */
    val panel: Dp = 26.dp,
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
    /** A drawn scene beside the text of a card, on a tile, and at the top of an empty page. */
    val sceneCard: Dp = 104.dp,
    val sceneHero: Dp = 118.dp,
    val chevron: Dp = 18.dp,
    val sceneSmall: Dp = 76.dp,
    val sceneEmpty: Dp = 144.dp,
    /** The heart between the two on the Home hero. */
    val heroHeart: Dp = 58.dp,
    /** The numbered step markers on Tonight. */
    val stepMark: Dp = 26.dp,
    /** The "On this day" card of Memories and Home (mockup `11-memories.html` `.otd`). */
    val onThisDayHeight: Dp = 230.dp,
    /** The square photo of a timeline memory (mockup `.mem .photo`). */
    val memoryPhoto: Dp = 92.dp,
    /** The cover of a memory detail, under the status bar (mockup `12-memory.html` `.cover`). */
    val memoryCover: Dp = 360.dp,
    /** The photo thumbnails on the cover (mockup `.thumbs i`). */
    val memoryThumb: Dp = 44.dp,
    /** The envelope tile of a letter card (mockup `13-letters.html` `.ph`). */
    val letterTile: Dp = 62.dp,
    /** The envelope art at the top of a letter (its flap opens over one second). */
    val letterEnvelope: Dp = 168.dp,
    /** One "Open when…" moment in the write sheet (mockup `.tmpl button`). */
    val letterOccasion: Dp = 56.dp,
    /** A day cell of the month grid (mockup `15-calendar.html` `.grid span`). */
    val calendarDay: Dp = 40.dp,
    /** The dot under a day that has events, by kind (mockup `.grid span i u`). */
    val calendarDot: Dp = 4.dp,
    /** The coloured bar at the side of an event row (mockup `.ev .bar`). */
    val calendarBar: Dp = 3.dp,
    /** The date column of an event row (mockup `.ev .when`). */
    val calendarWhen: Dp = 64.dp,
    /** The 24-hour ring that shows when the couple's day starts. */
    val dayDial: Dp = 208.dp,
    /** The fan of today's question cards: on Home's card and in the header of the questions page. */
    val deckCard: Dp = 172.dp,
    val deckCardSmall: Dp = 140.dp,
    val deckHero: Dp = 200.dp,
    /** The cover on a song's page, and beside the partner's Song of the moment (M21A). */
    val songCover: Dp = 280.dp,
    /** On the page of "Listen together": while the song plays, and before it does. */
    val songCoverShared: Dp = 256.dp,
    val songCoverWaiting: Dp = 200.dp,
    val songCoverWaitingSmall: Dp = 148.dp,
    val songCoverCard: Dp = 84.dp,
    /** The cover under a feed row. */
    val songCoverRow: Dp = 48.dp,
    /** The smallest height a row may have when a tap does something. */
    val touch: Dp = 48.dp,
    /** The big play button of a song's page (M21B). */
    val playButton: Dp = 68.dp,
    /** The record player on an empty "Our songs". */
    val songScene: Dp = 190.dp,
    val recordButton: Dp = 104.dp,
    val waveform: Dp = 320.dp,
    val recordRings: Dp = 196.dp,
    /** The bar on which the seconds of a clip are chosen (M21E). */
    val clipBar: Dp = 60.dp,
    /** The turning record of a round, and the cover of a question of "Who sent it?". */
    val recordPlayer: Dp = 236.dp,
    val questionCover: Dp = 200.dp,
)

val LocalFloveSizes = staticCompositionLocalOf { FloveSizes() }
