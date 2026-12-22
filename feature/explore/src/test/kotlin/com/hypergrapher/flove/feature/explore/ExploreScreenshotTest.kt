package com.hypergrapher.flove.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.data.PartnerPlace
import com.hypergrapher.flove.core.designsystem.FloveSheetSurface
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.GameFixtures
import com.hypergrapher.flove.core.testing.captureScreen
import com.hypergrapher.flove.core.ui.games.ComfortSheet
import com.hypergrapher.flove.core.ui.games.GamePremiumSheet
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Explore, the type pages, the sheets and history, each on the modern phone in English and the small one in German. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ExploreScreenshotTest(
    @Suppress("UNUSED_PARAMETER") name: String,
    private val device: FloveDevice,
    private val locale: FloveLocale,
) {
    @get:Rule val rule = createComposeRule()

    private val playing =
        ExploreUiState(explore = GameFixtures.playing, people = GameFixtures.people, now = GameFixtures.now)

    private fun shoot(
        name: String,
        scrollToEnd: Boolean = false,
        content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
    ) = rule.captureScreen(name, device, locale, scrollToEnd = scrollToEnd, settleMillis = SETTLE_MILLIS) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { content() }
    }

    private fun sheet(
        name: String,
        content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
    ) = shoot(name) {
        FloveSheetSurface(Modifier.align(Alignment.BottomCenter), content = content)
    }

    @Test fun newCouple() =
        shoot("Explore_NewCouple") {
            ExploreContent(playing.copy(explore = GameFixtures.newCouple), ExploreRoutes(), ExploreActions())
        }

    @Test fun playing() =
        shoot("Explore_Playing") {
            ExploreContent(playing.copy(partnerHere = PartnerPlace(null)), ExploreRoutes(), ExploreActions())
        }

    @Test fun playingEnd() =
        shoot("Explore_Playing", scrollToEnd = true) { ExploreContent(playing, ExploreRoutes(), ExploreActions()) }

    @Test fun freeDecks() =
        shoot("Explore_MyTurn", scrollToEnd = true) {
            ExploreContent(
                playing.copy(explore = GameFixtures.playing.copy(reveal = emptyList(), recent = emptyList())),
                ExploreRoutes(),
                ExploreActions(),
            )
        }

    @Test fun typePages() = type(GameType.KnowMe)

    @Test fun typeThisOrThat() = type(GameType.ThisOrThat)

    @Test fun typeMostLikely() = type(GameType.MostLikely)

    @Test fun typeDeepTalk() = type(GameType.DeepTalk)

    @Test fun typeEnd() = type(GameType.KnowMe, end = true)

    private fun type(
        type: GameType,
        end: Boolean = false,
    ) = shoot("GameType_$type", scrollToEnd = end) {
        GameTypeContent(
            type,
            playing,
            HistoryUiState(rounds = GameFixtures.finished, loading = false),
            ExploreRoutes(),
            ExploreActions(),
            {},
            {},
        )
    }

    @Test fun deckSheet() =
        sheet("Sheet_Deck") {
            DeckSheet(
                ExploreSheet.Deck(GameFixtures.playing.decks.first(), GameFixtures.deckPrompts),
                playing,
                {},
                {},
                {},
            )
        }

    @Test fun premiumSheet() = sheet("Sheet_Premium") { GamePremiumSheet("Inner Weather", {}, {}) }

    @Test fun comfortSheet() = sheet("Sheet_Comfort") { ComfortSheet(2, 1, "Deniz", false, {}, {}) }

    @Test fun history() = history("History", false)

    @Test fun historyEnd() = history("History", true)

    private fun history(
        name: String,
        end: Boolean,
    ) = shoot(name, scrollToEnd = end) {
        HistoryContent(
            HistoryUiState(
                people = GameFixtures.people,
                open = GameFixtures.open.take(1),
                rounds = GameFixtures.finished,
                hidden = 3,
                story = GameFixtures.story,
                loading = false,
            ),
            GameFixtures.now,
            ExploreRoutes(),
            {},
            {},
            {},
            {},
        )
    }

    companion object {
        private const val SETTLE_MILLIS = 1500L

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun screens() =
            listOf(
                arrayOf<Any>("modern_en", FloveDevice.Modern, FloveLocale.En),
                arrayOf<Any>("small_de", FloveDevice.Small, FloveLocale.De),
            )
    }
}
