package com.hypergrapher.flove.feature.games

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveSheetSurface
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.GameFixtures
import com.hypergrapher.flove.core.testing.GrowFixtures
import com.hypergrapher.flove.core.testing.captureScreen
import com.hypergrapher.flove.core.ui.games.WishSheet
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Same Page, Wish List and Grow Together from intro to results, in English and on the small phone in German. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
@Suppress("TooManyFunctions")
abstract class GrowScreenshots(
    private val device: FloveDevice,
    private val locale: FloveLocale,
) {
    @get:Rule val rule = createComposeRule()

    private fun shoot(
        name: String,
        end: Boolean = false,
        content: @Composable BoxScope.() -> Unit,
    ) = rule.captureScreen(name, device, locale, scrollToEnd = end, settleMillis = SETTLE_MILLIS) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { content() }
    }

    private fun round(
        name: String,
        round: GameRound,
        page: RoundPage,
        end: Boolean = false,
        drafts: Map<String, String> = emptyMap(),
    ) = shoot(name, end) {
        val people = GameFixtures.people.copy(partnerId = "partner")
        RoundContent(RoundUiState(round, page, people, GameFixtures.playing, drafts = drafts), RoundActions())
    }

    private fun intro(
        name: String,
        deck: String,
        end: Boolean = false,
    ) = shoot(name, end) {
        val found = GameFixtures.decks.first { it.key == deck }
        IntroContent(IntroUiState(GameFixtures.newCouple, found, GameFixtures.people, false), IntroActions())
    }

    // --- Same Page

    @Test fun introSamePage() = intro("Intro_SamePage", "map-future")

    @Test fun playLine() =
        round("Play_SamePageLine", GameFixtures.inPlay(GrowFixtures.samePage, 1, 2), RoundPage.Play(0, "self"))

    @Test fun playRank() =
        round(
            "Play_SamePageRank",
            GameFixtures.inPlay(GrowFixtures.samePage, 1, 2),
            RoundPage.Play(1, "self"),
            drafts = mapOf("s2" to "signal,city"),
        )

    @Test fun revealLine() = round("Reveal_SamePage_Line", GrowFixtures.samePage, RoundPage.Reveal(0, false))

    @Test fun revealRank() = round("Reveal_SamePage_Rank", GrowFixtures.samePage, RoundPage.Reveal(1, false))

    @Test fun revealGap() = round("Reveal_SamePage_Gap", GrowFixtures.samePage, RoundPage.Reveal(2, false))

    @Test fun resultsSamePage() = round("Results_SamePage", GrowFixtures.samePage, RoundPage.Results(true))

    @Test fun resultsSamePageEnd() =
        round(
            "Results_SamePage",
            GrowFixtures.samePage,
            RoundPage.Results(true),
            end = true,
        )

    // --- Wish List

    @Test fun introWishList() = intro("Intro_WishList", "closer-with-care")

    @Test fun playWish() =
        round(
            "Play_WishList",
            GameFixtures.inPlay(GrowFixtures.wishList, 0),
            RoundPage.Play(0, "self"),
        )

    // review M15 H1: neither of these two ever promises a flip
    @Test fun waitingWishList() =
        round(
            "Waiting_WishList",
            GameFixtures.inPlay(GrowFixtures.wishList, GrowFixtures.wishList.card.size, 1),
            RoundPage.Waiting,
        )

    @Test fun waitingCheckUp() =
        round(
            "Waiting_CheckUp",
            GameFixtures.inPlay(GrowFixtures.checkUp, GrowFixtures.checkUp.card.size, 3),
            RoundPage.Waiting,
        )

    @Test fun readyWishList() =
        round(
            "Ready_WishList",
            GameFixtures.inPlay(GrowFixtures.wishList, GrowFixtures.wishList.card.size),
            RoundPage.Ready,
        )

    @Test fun sharedWishes() = round("Reveal_WishList", GrowFixtures.wishList, RoundPage.Together)

    @Test fun noSharedWishes() = round("Reveal_WishList_None", GrowFixtures.noWishes, RoundPage.Together)

    @Test fun resultsWishList() = round("Results_WishList", GrowFixtures.wishList, RoundPage.Results(true))

    @Test fun resultsWishListEnd() =
        round(
            "Results_WishList",
            GrowFixtures.wishList,
            RoundPage.Results(true),
            end = true,
        )

    // --- Grow Together

    @Test fun introCheckUp() = intro("Intro_CheckUp", "how-are-we-doing")

    @Test fun introCheckUpEnd() = intro("Intro_CheckUp", "how-are-we-doing", end = true)

    private val rating =
        GameFixtures
            .inPlay(
                GrowFixtures.checkUp,
                3,
            ).let { it.copy(body = it.body.copy(growth = null)) }
    private val rated = GameFixtures.inPlay(GrowFixtures.checkUp, 8).let { it.copy(body = it.body.copy(growth = null)) }

    @Test fun rate() = round("CheckUp_1Rate", rating, RoundPage.CheckUp(CheckUpStage.Rate))

    @Test fun pick() =
        round(
            "CheckUp_2Pick",
            rated,
            RoundPage.CheckUp(CheckUpStage.Pick),
            drafts = mapOf("focus" to "time"),
        )

    @Test fun wish() =
        round(
            "CheckUp_3Wish",
            rated,
            RoundPage.CheckUp(CheckUpStage.Wish),
            drafts = mapOf("focus" to "time", "wish" to "had one evening a week with no plans except each other"),
        )

    @Test fun growth() = round("Reveal_CheckUp", GrowFixtures.checkUp, RoundPage.Together)

    // the modern phone shows the whole page without scrolling
    @Test fun growthEnd() {
        assumeTrue(device == FloveDevice.Small)
        round("Reveal_CheckUp", GrowFixtures.checkUp, RoundPage.Together, end = true)
    }

    @Test fun growthGentle() = round("Reveal_CheckUp_Gentle", GrowFixtures.gentle, RoundPage.Together)

    @Test fun resultsCheckUp() = round("Results_CheckUp", GrowFixtures.withExperiment, RoundPage.Results(true))

    @Test fun resultsCheckUpEnd() =
        round(
            "Results_CheckUp",
            GrowFixtures.withExperiment,
            RoundPage.Results(true),
            end = true,
        )

    @Test fun resultsRepairKit() = round("Results_RepairKit", GrowFixtures.repairKit, RoundPage.Results(true))

    @Test fun wishSheet() =
        shoot("Sheet_Experiment") {
            FloveSheetSurface(Modifier.align(Alignment.BottomCenter)) {
                WishSheet(GrowFixtures.experiment.wishes, GameFixtures.people, false) {}
            }
        }

    private companion object {
        private const val SETTLE_MILLIS = 2500L
    }
}

/** Two classes, so that Gradle can run the two phones at the same time. */
class GrowModernScreenshotTest : GrowScreenshots(FloveDevice.Modern, FloveLocale.En)

class GrowSmallScreenshotTest : GrowScreenshots(FloveDevice.Small, FloveLocale.De)
