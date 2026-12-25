package com.hypergrapher.flove.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.data.PartnerPlace
import com.hypergrapher.flove.core.designsystem.FloveSheetSurface
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.games.BucketItem
import com.hypergrapher.flove.core.model.games.DeckPrompts
import com.hypergrapher.flove.core.model.games.ExploreState
import com.hypergrapher.flove.core.model.games.ExtrasState
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.LearnedSummary
import com.hypergrapher.flove.core.model.games.PlannedThing
import com.hypergrapher.flove.core.testing.ExtrasFixtures
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.GameFixtures
import com.hypergrapher.flove.core.testing.GrowFixtures
import com.hypergrapher.flove.core.testing.captureScreen
import com.hypergrapher.flove.core.ui.games.ComfortSheet
import com.hypergrapher.flove.core.ui.games.ExperimentActions
import com.hypergrapher.flove.core.ui.games.GamePremiumSheet
import kotlinx.coroutines.flow.drop
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Explore, the type pages, the sheets and history, each on the modern phone in English and the small one in German. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
abstract class ExploreScreenshots(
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

    // review M19 L13: the error pages with their cloud, on the small phone too
    @Test fun exploreFailed() =
        shoot("Explore_Failed") {
            ExploreContent(ExploreUiState(failed = true), ExploreRoutes(), ExploreActions())
        }

    @Test fun historyFailed() =
        shoot("History_Failed") {
            HistoryContent(
                HistoryUiState(failed = true, loading = false),
                GameFixtures.now,
                ExploreRoutes(),
                {},
                {},
                {},
                {},
            )
        }

    @Test fun learnedFailed() =
        shoot("Learned_Failed") {
            LearnedContent(LearnedUiState(failed = true), ExploreRoutes(), ExperimentActions(), {}, {})
        }

    @Test fun newCouple() =
        shoot("Explore_NewCouple") {
            ExploreContent(playing.copy(explore = GameFixtures.newCouple), ExploreRoutes(), ExploreActions())
        }

    @Test fun playing() =
        shoot("Explore_Playing") {
            ExploreContent(playing.copy(partnerHere = PartnerPlace(null)), ExploreRoutes(), ExploreActions())
        }

    @Test fun beyondGames() =
        shoot("Explore_Beyond", scrollToEnd = true) {
            ExploreContent(
                playing.copy(extras = ExtrasFixtures.full, songGames = SongGamesWaiting(clip = true, who = true)),
                ExploreRoutes(),
                ExploreActions(),
            )
        }

    @Test fun beyondGamesNew() =
        shoot("Explore_BeyondNew", scrollToEnd = true) {
            ExploreContent(playing.copy(extras = ExtrasFixtures.empty), ExploreRoutes(), ExploreActions())
        }

    // review M16 H1
    @Test fun checkInFromLastWeek() =
        shoot("Explore_CheckInLate") {
            val late = ExtrasFixtures.plain.copy(partnerDoneAt = GameFixtures.now, lateUntil = ExtrasFixtures.lateUntil)
            ExploreContent(
                playing.copy(explore = GameFixtures.newCouple, extras = ExtrasFixtures.empty.copy(lateCheckin = late)),
                ExploreRoutes(),
                ExploreActions(),
            )
        }

    // review M16 H1
    @Test fun checkInFromLastWeekWaits() =
        shoot("Explore_CheckInLateWaiting", scrollToEnd = true) {
            val late = ExtrasFixtures.waiting.copy(lateUntil = ExtrasFixtures.lateUntil)
            ExploreContent(
                playing.copy(extras = ExtrasFixtures.full.copy(checkin = null, lateCheckin = late)),
                ExploreRoutes(),
                ExploreActions(),
            )
        }

    @Test fun checkInIsMyMove() =
        shoot("Explore_CheckInMove") {
            ExploreContent(
                playing.copy(
                    explore = GameFixtures.newCouple,
                    extras =
                        ExtrasFixtures.empty.copy(
                            checkin = ExtrasFixtures.fresh.copy(partnerDoneAt = GameFixtures.now),
                        ),
                ),
                ExploreRoutes(),
                ExploreActions(),
            )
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

    @Test fun typeSamePage() = type(GameType.SamePage, explore = GrowFixtures.limited)

    @Test fun typeWishList() = type(GameType.WishList)

    @Test fun typeGrowTogether() = type(GameType.GrowTogether, explore = GrowFixtures.limited)

    @Test fun typeEnd() = type(GameType.KnowMe, end = true)

    private fun type(
        type: GameType,
        end: Boolean = false,
        explore: ExploreState = GameFixtures.playing,
        name: String = type.name,
    ) = shoot("GameType_$name", scrollToEnd = end) {
        GameTypeContent(
            type,
            playing.copy(explore = explore),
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
                {},
            )
        }

    @Test fun lockedDeckSheet() =
        sheet("Sheet_DeckLevel") {
            val deck = GrowFixtures.limited.decks.first { it.key == "map-future" }
            DeckSheet(ExploreSheet.Deck(deck, DeckPrompts(deck)), playing, {}, {}, {}, {})
        }

    // review M15 L18: the deck card that says when the next check-up is
    @Test fun limitedDecks() =
        type(
            GameType.GrowTogether,
            end = true,
            explore = GrowFixtures.limited,
            name = "CheckUpUsed",
        )

    /** The first wish is on the bucket list, the second in the calendar. */
    private fun wanted(learned: LearnedSummary): ExtrasState {
        val wishes = learned.wishes.orEmpty()
        return ExtrasFixtures.empty.copy(
            bucket = wishes.take(1).map { BucketItem("b1", it.title, BucketItem.WISH_LIST, it.key) },
            plans = wishes.drop(1).take(1).map { PlannedThing(it.title, GameFixtures.now) },
        )
    }

    private fun learned(
        name: String,
        learned: LearnedSummary,
        end: Boolean = false,
    ) = shoot(name, scrollToEnd = end) {
        LearnedContent(
            LearnedUiState(GameFixtures.people, learned, wanted(learned)),
            ExploreRoutes(),
            ExperimentActions(),
            {},
            {},
        )
    }

    @Test fun learnedPremium() = learned("Learned", GrowFixtures.learned)

    @Test fun learnedPremiumEnd() = learned("Learned", GrowFixtures.learned, end = true)

    @Test fun learnedFreeEnd() = learned("Learned_Free", GrowFixtures.learnedFree, end = true)

    // review M16 L2: one more week of something we tried. The small phone shows the experiment only after scrolling.
    @Test fun learnedAgain() {
        assumeTrue(device == FloveDevice.Modern)
        learned(
            "Learned_Again",
            GrowFixtures.learned.copy(experiment = GrowFixtures.learned.experiment?.copy(triedBefore = true)),
        )
    }

    @Test fun learnedNew() = learned("Learned_New", LearnedSummary())

    @Test fun premiumSheet() = sheet("Sheet_Premium") { GamePremiumSheet("Inner Weather", {}, {}) }

    @Test fun comfortSheet() = sheet("Sheet_Comfort") { ComfortSheet(2, 1, "Deniz", false, {}, {}) }

    @Test fun history() = history("History", false)

    @Test fun historyEnd() = history("History", true)

    // review M15 L18: the whole Know Me chart
    @Test fun historyCharts() =
        shoot("History_Charts", scrollToEnd = true) {
            HistoryContent(
                HistoryUiState(people = GameFixtures.people, timeline = GrowFixtures.timeline, loading = false),
                GameFixtures.now,
                ExploreRoutes(),
                {},
                {},
                {},
                {},
            )
        }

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
                timeline = GrowFixtures.timeline.takeIf { !end },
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

    private companion object {
        private const val SETTLE_MILLIS = 1500L
    }
}

/** Two classes, so that Gradle can run the two phones at the same time. */
class ExploreModernScreenshotTest : ExploreScreenshots(FloveDevice.Modern, FloveLocale.En)

class ExploreSmallScreenshotTest : ExploreScreenshots(FloveDevice.Small, FloveLocale.De)
