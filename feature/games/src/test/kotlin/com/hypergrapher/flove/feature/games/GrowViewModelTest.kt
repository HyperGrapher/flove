package com.hypergrapher.flove.feature.games

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.GameFixtures
import com.hypergrapher.flove.core.testing.GrowFixtures
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.seconds

/** The inputs of Same Page, Wish List and Grow Together, as the view model turns them into answers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GrowViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun play(
        round: GameRound,
        body: suspend TestScope.(RoundViewModel, FeatureEnv) -> Unit,
    ) = runTest(main.dispatcher, timeout = 30.seconds) {
        val env = FeatureEnv(context, backgroundScope)
        env.coupleSource.snapshot = TEST_COUPLE
        env.couples.refresh()
        env.gamesSource.state = GameFixtures.playing
        env.gamesSource.rounds[round.card.id] = round
        val vm =
            RoundViewModel(
                round.card.id,
                null,
                SavedStateHandle(),
                env.games,
                env.gamesLive,
                env.feed,
                env.extras,
                env.gamePeople,
            )
        backgroundScope.launch { vm.state.collect {} }
        backgroundScope.launch { vm.whileOnScreen() }
        body(vm, env)
        env.close()
    }

    private suspend fun RoundViewModel.until(check: (RoundUiState) -> Boolean) = state.first(check)

    @Test
    fun theTopThreeAreSavedOnceAllAreThere() =
        play(GameFixtures.inPlay(GrowFixtures.samePage, 1)) { vm, env ->
            val prompt = vm.until { it.page == RoundPage.Play(1, "self") }.round!!.prompts[1]
            vm.onRank("s2", "signal")
            vm.until { it.picks(prompt) == listOf("signal") }
            vm.onRank("s2", "city")
            vm.until { it.picks(prompt).size == 2 }
            // taking the first back moves the second up
            vm.onRank("s2", "signal")
            vm.until { it.picks(prompt) == listOf("city") }
            assertTrue(env.gamesSource.calls.none { it.startsWith("answer s2") })
            vm.onRank("s2", "roots")
            vm.until { it.picks(prompt).size == 2 }
            vm.onRank("s2", "skill")
            val done =
                vm.until {
                    it.round!!
                        .prompts[1]
                        .mine
                        .isNotEmpty()
                }
            val top =
                done.round!!
                    .prompts[1]
                    .mine
                    .getValue("self")
                    .value!!
                    .top
            assertEquals(listOf("city", "roots", "skill"), top)
            // a fourth tap changes nothing, and the card stays until Next
            vm.onRank("s2", "festival")
            assertEquals(RoundPage.Play(1, "self"), vm.state.value.page)
            assertEquals(
                3,
                vm.state.value
                    .picks(prompt)
                    .size,
            )
        }

    @Test
    fun aWishIsAnsweredWithOneSwipeAndGoesOn() =
        play(GameFixtures.inPlay(GrowFixtures.wishList, 0)) { vm, _ ->
            vm.until { it.page == RoundPage.Play(0, "self") }
            vm.onAnswer(GameValue(consent = "maybe"), goOn = true)
            val next = vm.until { it.page == RoundPage.Play(1, "self") }
            assertEquals(
                "maybe",
                next.round!!
                    .prompts[0]
                    .mine
                    .getValue("self")
                    .value!!
                    .consent,
            )
        }

    @Test
    fun theCheckUpHandsOverTheAreaAndTheWish() {
        val round = GameFixtures.inPlay(GrowFixtures.checkUp, 6).let { it.copy(body = it.body.copy(growth = null)) }
        play(round) { vm, env ->
            vm.until { it.page == RoundPage.CheckUp(CheckUpStage.Rate) }
            vm.onRate("goals", 2)
            vm.until {
                it.round!!
                    .prompt("goals")!!
                    .mine
                    .isNotEmpty()
            }
            // "Leave the rest out" passes the last area and goes on
            vm.onPassRest()
            vm.until { it.page == RoundPage.CheckUp(CheckUpStage.Pick) }
            vm.until {
                it.round!!
                    .prompt("distance")!!
                    .mine["self"]
                    ?.passed == true
            }
            // nothing picked yet: Next stays here
            vm.onStage()
            assertEquals(RoundPage.CheckUp(CheckUpStage.Pick), vm.state.value.page)
            vm.onDraft(RoundUiState.FOCUS, "time")
            vm.until { it.focus == "time" }
            vm.onStage()
            vm.until { it.page == RoundPage.CheckUp(CheckUpStage.Wish) }
            vm.onDraft(RoundUiState.WISH, " kept Thursdays free ")
            vm.until { it.wish.isNotBlank() }
            vm.onStage()
            env.gamesSource.awaitCall("finish")
            val sent = env.gamesSource.calls.filter { it.startsWith("growth") || it.startsWith("finish") }
            assertEquals(listOf("growth g1 time kept Thursdays free", "finish g1"), sent)
        }
    }

    // review M15 L19: a refused check-up finish says so and keeps the wish in the field
    @Test
    fun aRefusedCheckUpFinishKeepsTheWish() {
        val round = GameFixtures.inPlay(GrowFixtures.checkUp, 8).let { it.copy(body = it.body.copy(growth = null)) }
        play(round) { vm, env ->
            env.gamesSource.refuse = "growth"
            env.gamesSource.refusal = IllegalStateException("FLOVE:INVALID:round")
            vm.until { it.page == RoundPage.CheckUp(CheckUpStage.Pick) }
            vm.onDraft(RoundUiState.FOCUS, "time")
            vm.until { it.focus == "time" }
            vm.onStage()
            vm.until { it.page == RoundPage.CheckUp(CheckUpStage.Wish) }
            vm.onDraft(RoundUiState.WISH, "kept Thursdays free")
            vm.until { it.wish.isNotBlank() }
            vm.onStage()
            val after = vm.until { it.notice != null && it.page == RoundPage.CheckUp(CheckUpStage.Wish) }
            assertEquals("kept Thursdays free", after.wish)
            assertEquals("time", after.focus)
        }
    }

    @Test
    fun oneOfTheTwoWishesBecomesTheExperiment() =
        play(GrowFixtures.checkUp) { vm, env ->
            vm.until { it.page == RoundPage.Together }
            vm.onSheet(RoundSheet.ChooseWish)
            vm.onExperiment("partner")
            val state = vm.until { it.page == RoundPage.Results(fresh = true) }
            assertEquals(null, state.sheet)
            assertTrue(env.gamesSource.calls.any { it.startsWith("experiment g1 partner") })
        }
}
