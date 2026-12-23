package com.hypergrapher.flove.feature.games

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.data.ThreadSyncAction
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.RoundCard
import com.hypergrapher.flove.core.network.CardFlip
import com.hypergrapher.flove.core.network.GamePlace
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.GameFixtures
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Instant
import kotlin.time.Duration.Companion.seconds

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoundViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private suspend fun TestScope.env(round: GameRound? = null): FeatureEnv {
        val env = FeatureEnv(context, backgroundScope)
        env.coupleSource.snapshot = TEST_COUPLE
        env.couples.refresh()
        env.gamesSource.state = GameFixtures.playing
        round?.let { env.gamesSource.rounds[it.card.id] = it }
        return env
    }

    private fun TestScope.open(
        env: FeatureEnv,
        round: GameRound,
        prompt: String? = null,
        handle: SavedStateHandle = SavedStateHandle(),
        onScreen: Boolean = true,
    ): RoundViewModel {
        val vm =
            RoundViewModel(
                round.card.id,
                prompt,
                handle,
                env.games,
                env.gamesLive,
                env.feed,
                env.extras,
                env.gamePeople,
            )
        backgroundScope.launch { vm.state.collect {} }
        if (onScreen) backgroundScope.launch { vm.whileOnScreen() }
        return vm
    }

    private fun test(body: suspend TestScope.() -> Unit) =
        runTest(main.dispatcher, timeout = 30.seconds, testBody = body)

    private suspend fun RoundViewModel.on(page: RoundPage) = state.first { it.page == page }

    @Test
    fun oneTapAnswersAndGoesOn() =
        test {
            val round = GameFixtures.inPlay(GameFixtures.thisOrThat, 0)
            val env = env(round)
            val vm = open(env, round)
            vm.on(RoundPage.Play(0, "self"))
            vm.onAnswer(GameValue(option = "rise"), goOn = true)
            // the page and the round come from two flows: the answer may reach the state after the next page does
            val state =
                vm.state.first {
                    it.page == RoundPage.Play(1, "self") && it.round
                        ?.prompts
                        ?.get(0)
                        ?.mine
                        ?.get("self") != null
                }
            assertEquals(
                "rise",
                state.round!!
                    .prompts[0]
                    .mine["self"]!!
                    .value!!
                    .option,
            )
            env.gamesSource.awaitCall("answer t1 self rise")
            env.close()
        }

    @Test
    fun answersWaitOnThePhoneWithoutInternet() =
        test {
            val round = GameFixtures.inPlay(GameFixtures.thisOrThat, 0)
            val env = env(round)
            val vm = open(env, round)
            vm.on(RoundPage.Play(0, "self"))
            env.gamesSource.error = IOException("offline")
            vm.onAnswer(GameValue(option = "rise"), goOn = true)
            vm.on(RoundPage.Play(1, "self"))
            assertTrue(env.gamesSource.calls.none { it.startsWith("answer") })
            env.gamesSource.error = null
            env.games.sendQueue()
            assertTrue("answer t1 self rise" in env.gamesSource.calls)
            env.close()
        }

    @Test
    fun finishingWithAPartnerWhoPlayedOpensTheReveal() =
        test {
            val round = GameFixtures.inPlay(GameFixtures.thisOrThat, 4)
            val env = env(round)
            val vm = open(env, round)
            vm.on(RoundPage.Ready)
            vm.onFinish()
            vm.on(RoundPage.Reveal(0, false))
            env.close()
        }

    @Test
    fun theRevealFlipsSkipsAndIsMarkedOnce() =
        test {
            val round = GameFixtures.knowMe
            val env = env(round)
            val vm = open(env, round)
            vm.on(RoundPage.Reveal(0, false))
            vm.onFlip("k1")
            vm.on(RoundPage.Reveal(0, true))
            vm.onNextCard()
            vm.on(RoundPage.Reveal(1, false))
            vm.onSkipToResults()
            vm.on(RoundPage.Results(fresh = true))
            env.gamesSource.awaitCall("revealed r1")
            assertEquals(1, env.gamesSource.calls.count { it == "revealed r1" })
            env.close()
        }

    /** The round and its place arrive on different threads; about one opening in eight used to be lost. */
    @Test
    fun everyOpenedRevealIsMarkedAsSeen() =
        repeat(OPENINGS) {
            test {
                val env = env(GameFixtures.knowMe)
                val vm = open(env, GameFixtures.knowMe)
                vm.on(RoundPage.Reveal(0, false))
                env.gamesSource.awaitCall("revealed r1")
                env.close()
            }
        }

    @Test
    fun aLiveCardWaitsForThePartnersSignal() =
        test {
            val sealed = GameFixtures.inPlay(GameFixtures.mostLikely, 0, 0)
            val round = sealed.copy(card = sealed.card.copy(mode = RoundCard.MODE_LIVE))
            val env = env(round)
            env.gamesRoom.places.value =
                listOf(GamePlace("partner", GamePlace.ROUND, round.card.id))
            val vm = open(env, round)
            vm.state.first { it.partnerInRound && it.page == RoundPage.Play(0, "self") }
            vm.onAnswer(GameValue(who = "me"), goOn = true)
            vm.on(RoundPage.Card(0, false))
            // the partner answered: the card is open, and their phone turns it
            val open = GameFixtures.mostLikely.prompts[0]
            val prompts = listOf(open) + round.prompts.drop(1)
            env.gamesSource.rounds[round.card.id] = round.copy(body = round.body.copy(prompts = prompts))
            env.games.refreshRound(round.card.id)
            env.gamesRoom.partnerFlips.emit(CardFlip(round.card.id, "m1"))
            vm.on(RoundPage.Card(0, true))
            vm.onNextCard()
            vm.on(RoundPage.Play(1, "self"))
            env.close()
        }

    @Test
    fun aDeepTalkDraftSurvivesTheProcess() =
        test {
            val round = GameFixtures.inPlay(GameFixtures.deepTalk, 1, 0)
            val env = env(round)
            val handle = SavedStateHandle()
            val vm = open(env, round, handle = handle)
            vm.on(RoundPage.Play(1, "self"))
            vm.onDraft("d2", "That I am")
            val again = open(env, round, handle = handle)
            assertEquals("That I am", again.on(RoundPage.Play(1, "self")).drafts["d2"])
            again.onShare("d2")
            again.on(RoundPage.Play(2, "self"))
            env.gamesSource.awaitCall("answer d2 self That I am")
            env.close()
        }

    // review M14 H1
    @Test
    fun aRefusedDeepTalkAnswerIsSaidAndTheTextStays() =
        test {
            val round = GameFixtures.inPlay(GameFixtures.deepTalk, 1, 0)
            val env = env(round)
            val vm = open(env, round)
            vm.on(RoundPage.Play(1, "self"))
            // the partner's answer opened the card while I was writing
            val prompts = round.prompts.map { if (it.id == "d2") it.copy(open = true) else it }
            env.gamesSource.rounds[round.card.id] = round.copy(body = round.body.copy(prompts = prompts))
            env.gamesSource.refuse = "answer d2"
            vm.onDraft("d2", "Too late")
            vm.onShare("d2")
            val state = vm.state.first { it.notice == RoundNotice.CardWasOpen }
            assertEquals("Too late", state.drafts["d2"])
            assertEquals(RoundPage.Play(1, "self"), state.page)
            env.close()
        }

    // review M14 H1
    @Test
    fun aRefusedFinishSaysThatAnswersAreMissing() =
        test {
            val round = GameFixtures.inPlay(GameFixtures.thisOrThat, 4)
            val env = env(round)
            val vm = open(env, round)
            vm.on(RoundPage.Ready)
            env.gamesSource.refuse = "finish"
            env.gamesSource.refusal = IllegalStateException("FLOVE:INVALID:unanswered")
            vm.onFinish()
            vm.state.first { it.notice == RoundNotice.AnswersMissing }
            env.close()
        }

    // review M14 H2
    @Test
    fun aThreadSignalBringsThePartnersMessageIntoTheOpenSheet() =
        test {
            val round = GameFixtures.knowMe
            val env = env(round)
            val vm = open(env, round, prompt = "k2")
            vm.state.first { (it.sheet as? RoundSheet.Thread)?.messages != null }
            env.gamesSource.threads["k2"] = listOf(ThreadMessage("m1", "k2", "partner", "Tell me more", Instant.EPOCH))
            val prompts = round.prompts.map { if (it.id == "k2") it.copy(messages = 1) else it }
            env.gamesSource.rounds[round.card.id] = round.copy(body = round.body.copy(prompts = prompts))
            ThreadSyncAction(env.questions, env.games, env.extras).refresh("couple1")
            // the sheet has the new message, and the card counts it
            vm.state.first {
                (it.sheet as? RoundSheet.Thread)?.messages?.size == 1 && it.round?.prompt("k2")?.messages == 1
            }
            env.close()
        }

    // review M14 M1
    @Test
    fun anOlderRoundOfAFreeCoupleIsLockedNotBroken() =
        test {
            val env = env()
            env.gamesSource.error = IllegalStateException("FLOVE:PREMIUM_REQUIRED")
            val vm = open(env, GameFixtures.knowMe)
            vm.on(RoundPage.Locked)
            env.close()
        }

    // review M14 M2
    @Test
    fun passOnTheGuessKeepsMyOwnAnswer() =
        test {
            val round = GameFixtures.inPlay(GameFixtures.knowMe, 0)
            val env = env(round)
            val vm = open(env, round)
            vm.on(RoundPage.Play(0, "self"))
            val option =
                round.prompts[0]
                    .body.options[0]
                    .key
            vm.onAnswer(GameValue(option = option), goOn = true)
            vm.on(RoundPage.Play(0, "guess"))
            vm.onPass()
            vm.on(RoundPage.Play(1, "self"))
            env.gamesSource.awaitCall("pass k1 guess")

            // the page can turn before the pass has come back through Room
            fun RoundUiState.mine() = this.round!!.prompts[0].mine
            val mine = vm.state.first { it.mine()["guess"]?.passed == true }.mine()
            assertEquals(option, mine["self"]!!.value!!.option)
            assertTrue(mine["guess"]!!.passed)
            env.close()
        }

    // review M14 M5
    @Test
    fun aRecreatedScreenOpensAtTheSameRevealCard() =
        test {
            val round = GameFixtures.knowMe
            val env = env(round)
            val handle = SavedStateHandle()
            val vm = open(env, round, handle = handle)
            vm.on(RoundPage.Reveal(0, false))
            vm.onFlip("k1")
            vm.onNextCard()
            vm.on(RoundPage.Reveal(1, false))
            vm.onFlip("k2")
            vm.on(RoundPage.Reveal(1, true))
            val again = open(env, round, handle = handle)
            again.on(RoundPage.Reveal(1, true))
            env.close()
        }

    // review M14 L5
    @Test
    fun aSecondNudgeSaysNudgedToday() =
        test {
            val round = GameFixtures.knowMe
            val env = env(round)
            val vm = open(env, round)
            vm.on(RoundPage.Reveal(0, false))
            env.gamesSource.refuse = "nudge"
            env.gamesSource.refusal = IllegalStateException("FLOVE:LIMIT:nudge")
            vm.onNudge()
            vm.state.first { it.notice == RoundNotice.NudgedToday }
            env.close()
        }

    @Test
    fun theSameReactionAgainTakesItBack() =
        test {
            val round = GameFixtures.knowMe
            val env = env(round)
            val vm = open(env, round)
            vm.on(RoundPage.Reveal(0, false))
            vm.onReact("k1", "love")
            env.gamesSource.awaitCall("react")
            assertTrue("react k1 null" in env.gamesSource.calls)
            env.close()
        }

    @Test
    fun aMessageIsPostedAndAFailedOneStaysInTheField() =
        test {
            val round = GameFixtures.knowMe
            val env = env(round)
            val vm = open(env, round, prompt = "k2")
            vm.state.first { (it.sheet as? RoundSheet.Thread)?.messages != null }
            env.gamesSource.refuse = "post"
            env.gamesSource.refusal = IOException("offline")
            vm.onMessage("Coffee?")
            vm.onSend()
            assertEquals("Coffee?", vm.state.first { (it.sheet as? RoundSheet.Thread)?.sendFailed == true }.message)
            vm.onSend()
            // the round's refresh can bring the message into the thread before the field is cleared, or after
            val sent =
                vm.state.first {
                    it.message.isEmpty() &&
                        !(it.sheet as RoundSheet.Thread).messages.isNullOrEmpty()
                }
            assertEquals(1, (sent.sheet as RoundSheet.Thread).messages?.size)
            env.close()
        }

    @Test
    fun playingAgainOpensTheNextRoundOrExplainsPremium() =
        test {
            val card = GameFixtures.knowMe.card.copy(myRevealedAt = Instant.EPOCH)
            val round = GameFixtures.knowMe.copy(card = card)
            val env = env(round)
            env.gamesSource.startedRound = "r9"
            val vm = open(env, round)
            vm.on(RoundPage.Results(fresh = false))
            env.gamesSource.refuse = "start"
            env.gamesSource.refusal = IllegalStateException("FLOVE:PREMIUM_REQUIRED:deck")
            vm.onPlayAgain()
            assertEquals(RoundSheet.Premium("Little Things"), vm.state.first { it.sheet != null }.sheet)
            vm.onPlayAgain()
            assertEquals(RoundNav.Round("r9"), vm.nav.first())
            env.close()
        }

    @Test
    fun endingLeavesTheRoundAndAnUnknownRoundIsGone() =
        test {
            val round = GameFixtures.inPlay(GameFixtures.knowMe, 1)
            val env = env(round)
            val vm = open(env, round)
            vm.on(RoundPage.Play(1, "self"))
            vm.onEndRound()
            assertEquals(RoundNav.Close, vm.nav.first())
            assertTrue("end r1" in env.gamesSource.calls)
            val gone = open(env, round.copy(card = round.card.copy(id = "nope")))
            gone.on(RoundPage.Gone)
            env.close()
        }

    @Test
    fun theIntroStartsLiveOnlyWhileThePartnerIsHere() =
        test {
            val env = env()
            env.gamesSource.startedRound = "r7"
            val vm = IntroViewModel("little-things", true, env.games, env.gamesLive, env.gamePeople)
            backgroundScope.launch { vm.state.collect {} }
            backgroundScope.launch { vm.whileOnScreen() }
            val alone = vm.state.first { it.deck != null }
            assertFalse(alone.live)
            env.gamesRoom.places.value = listOf(GamePlace("partner", GamePlace.EXPLORE))
            vm.state.first { it.live }
            vm.onStart()
            assertEquals(RoundNav.Round("r7"), vm.nav.first())
            assertTrue("start little-things live" in env.gamesSource.calls)
            env.close()
        }
}

private const val OPENINGS = 40
