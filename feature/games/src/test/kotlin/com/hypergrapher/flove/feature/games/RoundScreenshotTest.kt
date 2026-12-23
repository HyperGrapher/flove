package com.hypergrapher.flove.feature.games

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveSheetSurface
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.RoundCard
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.GameFixtures
import com.hypergrapher.flove.core.testing.captureScreen
import com.hypergrapher.flove.core.ui.games.ThreadActions
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every page of a round for the four games: modern phone in English, small phone in German. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
@Suppress("TooManyFunctions")
class RoundScreenshotTest(
    @Suppress("UNUSED_PARAMETER") name: String,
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

    private fun state(
        round: GameRound,
        page: RoundPage,
        here: Boolean = false,
    ) = RoundUiState(
        round,
        page,
        GameFixtures.people,
        GameFixtures.playing,
        partnerInRound = here,
        seen =
            round.prompts
                .filter { it.open }
                .map { it.id }
                .toSet(),
    )

    private fun round(
        name: String,
        round: GameRound,
        page: RoundPage,
        here: Boolean = false,
        end: Boolean = false,
    ) = shoot(name, end) { RoundContent(state(round, page, here), RoundActions()) }

    private fun sheet(
        name: String,
        content: @Composable ColumnScope.() -> Unit,
    ) = shoot(name) { FloveSheetSurface(Modifier.align(Alignment.BottomCenter), content = content) }

    // review M14 M1
    @Test fun locked() = shoot("Locked") { RoundContent(RoundUiState(page = RoundPage.Locked), RoundActions()) }

    // review M19 L13
    @Test fun introFailed() = shoot("Intro_Failed") { IntroContent(IntroUiState(failed = true), IntroActions()) }

    @Test fun roundFailed() =
        shoot(
            "Round_Failed",
        ) { RoundContent(RoundUiState(page = RoundPage.Failed), RoundActions()) }

    // --- Intro

    private fun intro(
        deck: Int,
        here: Boolean,
        end: Boolean = false,
    ) = shoot("Intro_${GameFixtures.decks[deck].type}", end) {
        IntroContent(
            IntroUiState(GameFixtures.newCouple, GameFixtures.decks[deck], GameFixtures.people, here, live = here),
            IntroActions(),
        )
    }

    @Test fun introKnowMe() = intro(0, here = false)

    @Test fun introKnowMeEnd() = intro(0, here = true, end = true)

    @Test fun introThisOrThat() = intro(2, here = false)

    @Test fun introMostLikely() = intro(4, here = false)

    @Test fun introDeepTalk() = intro(6, here = false)

    // --- Play

    @Test fun playKnowMe() =
        round(
            "Play_KnowMe",
            GameFixtures.inPlay(GameFixtures.knowMe, 0),
            RoundPage.Play(0, "self"),
        )

    @Test fun playKnowMeGuess() =
        round("Play_KnowMeGuess", GameFixtures.inPlay(GameFixtures.knowMe, 2, 2), RoundPage.Play(1, "guess"))

    @Test fun playKnowMeScale() =
        round("Play_KnowMeScale", GameFixtures.inPlay(GameFixtures.knowMe, 3, 1), RoundPage.Play(2, "self"))

    @Test fun playThisOrThat() =
        round("Play_ThisOrThat", GameFixtures.inPlay(GameFixtures.thisOrThat, 1), RoundPage.Play(1, "self"))

    @Test fun playThisOrThatLive() {
        val round = GameFixtures.inPlay(GameFixtures.thisOrThat, 2, 2)
        val live = round.copy(card = round.card.copy(mode = RoundCard.MODE_LIVE))
        round("Play_ThisOrThatLive", live, RoundPage.Play(2, "self"), here = true)
    }

    @Test fun playMostLikely() =
        round("Play_MostLikely", GameFixtures.inPlay(GameFixtures.mostLikely, 1, 0), RoundPage.Play(0, "self"))

    @Test fun playDeepTalk() =
        round("Play_DeepTalk", GameFixtures.inPlay(GameFixtures.deepTalk, 1, 2), RoundPage.Play(1, "self"))

    @Test fun ready() = round("Ready", GameFixtures.inPlay(GameFixtures.knowMe, 4), RoundPage.Ready)

    // --- Waiting

    @Test fun waiting() = round("Waiting", GameFixtures.inPlay(GameFixtures.knowMe, 4, 1), RoundPage.Waiting)

    @Test fun waitingDeepTalk() {
        val round = GameFixtures.inPlay(GameFixtures.deepTalk, 3, 1)
        val prompts = GameFixtures.deepTalk.prompts.take(1) + round.prompts.drop(1)
        val nudged = round.copy(round.card.copy(canNudge = false), round.body.copy(prompts = prompts))
        round("Waiting_DeepTalk", nudged, RoundPage.Waiting, end = true)
    }

    // --- Reveal

    private fun reveal(
        name: String,
        round: GameRound,
        index: Int,
        flipped: Boolean = true,
    ) = round("Reveal_$name", round, RoundPage.Reveal(index, flipped))

    @Test fun revealFront() = reveal("Front", GameFixtures.knowMe, 0, flipped = false)

    @Test fun revealSync() = reveal("KnowMe_SyncBoth", GameFixtures.knowMe, 0)

    @Test fun revealNew() = reveal("KnowMe_NowYouKnow", GameFixtures.knowMe, 1)

    @Test fun revealClose() = reveal("KnowMe_Close", GameFixtures.knowMe, 2)

    @Test fun revealDebate() = reveal("ThisOrThat_Debate", GameFixtures.thisOrThat, 0)

    @Test fun revealSame() = reveal("ThisOrThat_Same", GameFixtures.thisOrThat, 1)

    @Test fun revealBothMe() = reveal("MostLikely_BothMe", GameFixtures.mostLikely, 0)

    @Test fun revealAgree() = reveal("MostLikely_Agree", GameFixtures.mostLikely, 1)

    @Test fun revealDeepTalk() = reveal("DeepTalk", GameFixtures.deepTalk, 1)

    @Test fun liveCardWaits() {
        val round = GameFixtures.inPlay(GameFixtures.mostLikely, 1, 0)
        val live = round.copy(card = round.card.copy(mode = RoundCard.MODE_LIVE))
        round("Card_LiveWaits", live, RoundPage.Card(0, flipped = false), here = true)
    }

    // --- Results

    private fun results(
        type: GameType,
        round: GameRound,
        end: Boolean = false,
    ) = round("Results_$type", round, RoundPage.Results(fresh = true), end = end)

    @Test fun resultsKnowMe() = results(GameType.KnowMe, GameFixtures.knowMe)

    @Test fun resultsKnowMeEnd() = results(GameType.KnowMe, GameFixtures.knowMe, end = true)

    @Test fun resultsThisOrThat() = results(GameType.ThisOrThat, GameFixtures.thisOrThat)

    @Test fun resultsMostLikely() = results(GameType.MostLikely, GameFixtures.mostLikely)

    @Test fun resultsMostLikelyEnd() = results(GameType.MostLikely, GameFixtures.mostLikely, end = true)

    @Test fun resultsDeepTalk() = results(GameType.DeepTalk, GameFixtures.deepTalk)

    @Test fun resultsDeepTalkEnd() = results(GameType.DeepTalk, GameFixtures.deepTalk, end = true)

    @Test fun past() = round("Past", GameFixtures.knowMe, RoundPage.Results(fresh = false))

    // --- Sheets

    @Test fun closeSheet() = sheet("Sheet_Close") { CloseSheet(false, "Deniz", false, {}, {}, {}, {}) }

    @Test fun endSheet() = sheet("Sheet_End") { CloseSheet(true, "Deniz", false, {}, {}, {}, {}) }

    @Test fun deleteSheet() = sheet("Sheet_Delete") { DeleteSheet({}, {}) }

    @Test fun threadSheet() =
        sheet("Sheet_Thread") {
            val messages =
                listOf(
                    "me" to "Coffee machine?? I was so sure you'd be the blender",
                    "partner" to "I run everything quietly in the background and nobody notices until I'm gone.",
                    "me" to "Okay that's actually deep. I notice.",
                ).mapIndexed { i, (who, text) -> ThreadMessage("$i", "k2", who, text, GameFixtures.now) }
            ThreadSheet(
                RoundSheet.Thread("k2", messages),
                GameFixtures.knowMe.prompts[1],
                state(GameFixtures.knowMe, RoundPage.Results(true)),
                ThreadActions(),
            )
        }

    companion object {
        private const val SETTLE_MILLIS = 2500L

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun screens() =
            listOf(
                arrayOf<Any>("modern_en", FloveDevice.Modern, FloveLocale.En),
                arrayOf<Any>("small_de", FloveDevice.Small, FloveLocale.De),
            )
    }
}
