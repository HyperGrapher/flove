package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class GalleryScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun capture(
        section: GallerySection,
        device: FloveDevice,
        locale: FloveLocale,
    ) = composeRule.captureScreen("Gallery_${section.name}", device, locale) {
        Page { GallerySectionContent(section) }
    }

    @Composable
    private fun Page(content: @Composable () -> Unit) {
        Box(Modifier.background(FloveTheme.colors.bg)) { content() }
    }

    @Test fun foundations_modern_en() = capture(GallerySection.Foundations, FloveDevice.TallModern, FloveLocale.En)

    @Test fun buttons_modern_en() = capture(GallerySection.Buttons, FloveDevice.TallModern, FloveLocale.En)

    @Test fun cardsAndPills_modern_en() = capture(GallerySection.CardsAndPills, FloveDevice.TallModern, FloveLocale.En)

    @Test fun people_modern_en() = capture(GallerySection.People, FloveDevice.TallModern, FloveLocale.En)

    @Test fun inputs_modern_en() = capture(GallerySection.Inputs, FloveDevice.TallModern, FloveLocale.En)

    @Test fun selection_modern_en() = capture(GallerySection.Selection, FloveDevice.TallModern, FloveLocale.En)

    @Test fun moods_modern_en() = capture(GallerySection.Moods, FloveDevice.TallModern, FloveLocale.En)

    @Test fun lists_modern_en() = capture(GallerySection.Lists, FloveDevice.TallModern, FloveLocale.En)

    @Test fun navigation_modern_en() = capture(GallerySection.Navigation, FloveDevice.TallModern, FloveLocale.En)

    @Test fun feedback_modern_en() = capture(GallerySection.Feedback, FloveDevice.TallModern, FloveLocale.En)

    @Test fun brand_modern_en() = capture(GallerySection.Brand, FloveDevice.Modern, FloveLocale.En)

    @Test fun photos_modern_en() = capture(GallerySection.Photos, FloveDevice.TallModern, FloveLocale.En)

    @Test fun icons_modern_en() = capture(GallerySection.Icons, FloveDevice.TallModern, FloveLocale.En)

    @Test fun buttons_small_de() = capture(GallerySection.Buttons, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun inputs_small_de() = capture(GallerySection.Inputs, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun moods_small_de() = capture(GallerySection.Moods, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun navigation_small_de() = capture(GallerySection.Navigation, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun photos_small_de() = capture(GallerySection.Photos, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun scenes_modern_en() = capture(GallerySection.Scenes, FloveDevice.TallModern, FloveLocale.En)

    @Test fun scenes_small_de() = capture(GallerySection.Scenes, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun questions_modern_en() = capture(GallerySection.Questions, FloveDevice.TallModern, FloveLocale.En)

    @Test fun questions_small_de() = capture(GallerySection.Questions, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun gamesMarks_modern_en() = capture(GallerySection.GamesMarks, FloveDevice.TallModern, FloveLocale.En)

    @Test fun gamesExplore_modern_en() = capture(GallerySection.GamesExplore, FloveDevice.TallModern, FloveLocale.En)

    @Test fun gamesDecks_modern_en() = capture(GallerySection.GamesDecks, FloveDevice.TallModern, FloveLocale.En)

    @Test fun gamesPlay_modern_en() = capture(GallerySection.GamesPlay, FloveDevice.TallModern, FloveLocale.En)

    @Test fun gamesPicked_modern_en() = capture(GallerySection.GamesPicked, FloveDevice.TallModern, FloveLocale.En)

    @Test fun gamesReveal_modern_en() = capture(GallerySection.GamesReveal, FloveDevice.TallModern, FloveLocale.En)

    @Test fun gamesMotionFrames_modern_en() = capture(GallerySection.GamesMotionFrames, FloveDevice.TallModern, FloveLocale.En)

    @Test fun gamesResults_modern_en() = capture(GallerySection.GamesResults, FloveDevice.TallModern, FloveLocale.En)

    @Test fun gamesPages_modern_en() = capture(GallerySection.GamesPages, FloveDevice.TallModern, FloveLocale.En)

    @Test fun gamesSummary_modern_en() = capture(GallerySection.GamesSummary, FloveDevice.TallModern, FloveLocale.En)

    @Test fun gamesPages_small_de() = capture(GallerySection.GamesPages, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun gamesSummary_small_de() = capture(GallerySection.GamesSummary, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun gamesExplore_small_de() = capture(GallerySection.GamesExplore, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun gamesDecks_small_de() = capture(GallerySection.GamesDecks, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun gamesPlay_small_de() = capture(GallerySection.GamesPlay, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun gamesReveal_small_de() = capture(GallerySection.GamesReveal, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun gamesResults_small_de() = capture(GallerySection.GamesResults, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun gamesSamePage_modern_en() = capture(GallerySection.GamesSamePage, FloveDevice.TallModern, FloveLocale.En)

    @Test fun gamesSamePage_small_de() = capture(GallerySection.GamesSamePage, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun gamesWishes_modern_en() = capture(GallerySection.GamesWishes, FloveDevice.TallModern, FloveLocale.En)

    @Test fun gamesWishes_small_de() = capture(GallerySection.GamesWishes, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun gamesGrow_modern_en() = capture(GallerySection.GamesGrow, FloveDevice.TallModern, FloveLocale.En)

    @Test fun gamesGrow_small_de() = capture(GallerySection.GamesGrow, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun gamesLearned_modern_en() = capture(GallerySection.GamesLearned, FloveDevice.TallModern, FloveLocale.En)

    @Test fun gamesLearned_small_de() = capture(GallerySection.GamesLearned, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun extrasDoors_modern_en() = capture(GallerySection.ExtrasDoors, FloveDevice.TallModern, FloveLocale.En)

    @Test fun extrasDoors_small_de() = capture(GallerySection.ExtrasDoors, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun extrasDates_modern_en() = capture(GallerySection.ExtrasDates, FloveDevice.TallModern, FloveLocale.En)

    @Test fun extrasDates_small_de() = capture(GallerySection.ExtrasDates, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun extrasCup_modern_en() = capture(GallerySection.ExtrasCup, FloveDevice.TallModern, FloveLocale.En)

    @Test fun extrasCup_small_de() = capture(GallerySection.ExtrasCup, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun extrasBucket_modern_en() = capture(GallerySection.ExtrasBucket, FloveDevice.TallModern, FloveLocale.En)

    @Test fun extrasBucket_small_de() = capture(GallerySection.ExtrasBucket, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun extrasCalm_modern_en() = capture(GallerySection.ExtrasCalm, FloveDevice.TallModern, FloveLocale.En)

    @Test fun extrasCalm_small_de() = capture(GallerySection.ExtrasCalm, FloveDevice.TallSmall, FloveLocale.De)

    @Test fun location_modern_en() = capture(GallerySection.Location, FloveDevice.TallModern, FloveLocale.En)

    @Test fun location_small_de() = capture(GallerySection.Location, FloveDevice.TallSmall, FloveLocale.De)
}
