package com.hypergrapher.flove.feature.explore

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.games.ExploreState
import com.hypergrapher.flove.core.model.games.GameHistory
import com.hypergrapher.flove.core.model.games.GameType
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
class ExploreViewModelsTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private suspend fun TestScope.env(state: ExploreState): FeatureEnv {
        val env = FeatureEnv(context, backgroundScope)
        env.coupleSource.snapshot = TEST_COUPLE
        env.couples.refresh()
        env.gamesSource.state = state
        return env
    }

    private fun TestScope.explore(env: FeatureEnv): ExploreViewModel {
        val vm =
            ExploreViewModel(
                env.games,
                env.extras,
                env.gamesLive,
                env.gamePeople,
                env.clock,
                env.rounds,
                env.who,
                env.preferences,
            )
        backgroundScope.launch { vm.state.collect {} }
        backgroundScope.launch { vm.whileOnScreen() }
        return vm
    }

    private fun test(body: suspend TestScope.() -> Unit) =
        runTest(main.dispatcher, timeout = 30.seconds, testBody = body)

    private fun ExploreState.fresh() = copy(decks = decks.map { it.copy(openRound = null, lastPlayedAt = null) })

    // review M14 L4
    @Test
    fun theSecondPartnerStillSeesTheIntro() =
        test {
            val state = GameFixtures.newCouple.fresh()
            val played = state.copy(decks = state.decks.map { it.copy(lastPlayedAt = Instant.EPOCH) })
            val env = env(played)
            val vm = explore(env)
            val deck =
                vm.state
                    .first { it.explore != null }
                    .explore!!
                    .decks
                    .first { !it.premium }
            vm.onStart(deck)
            assertEquals(ExploreNav.Intro(deck.key, false), vm.nav.first())
            env.close()
        }

    // review M14 L8
    @Test
    fun aFailedRefreshOverACachedExploreSaysSo() =
        test {
            val env = env(GameFixtures.newCouple)
            env.games.refreshExplore()
            env.gamesSource.error = java.io.IOException("offline")
            val vm = explore(env)
            val state = vm.state.first { it.notice == ExploreNotice.Offline }
            assertEquals(false, state.failed)
            env.close()
        }

    @Test
    fun theFirstRoundOfATypeShowsHowItGoesAndLaterOnesStart() =
        test {
            val env = env(GameFixtures.newCouple.fresh())
            val vm = explore(env)
            val deck =
                vm.state
                    .first { it.explore != null }
                    .explore!!
                    .decks
                    .first { !it.premium }
            vm.onStart(deck)
            assertEquals(ExploreNav.Intro(deck.key, false), vm.nav.first())
            env.gamesSource.state =
                env.gamesSource.state.let { s ->
                    s.copy(
                        decks =
                            s.decks.map {
                                if (it.key ==
                                    deck.key
                                ) {
                                    it.copy(lastPlayedAt = Instant.EPOCH)
                                } else {
                                    it
                                }
                            },
                    )
                }
            vm.onRetry()
            vm.state.first { s -> s.explore!!.decks.any { it.lastPlayedAt != null } }
            vm.onStart(deck)
            assertEquals(ExploreNav.Round("round1"), vm.nav.first())
            vm.onStart(deck, intro = true)
            assertEquals(ExploreNav.Intro(deck.key, false), vm.nav.first())
            env.close()
        }

    @Test
    fun aPremiumDeckExplainsItselfAndAnOpenRoundGoesOn() =
        test {
            val env = env(GameFixtures.newCouple.fresh())
            val vm = explore(env)
            val decks =
                vm.state
                    .first { it.explore != null }
                    .explore!!
                    .decks
            val premium = decks.first { it.premium }
            vm.onDeck(premium)
            assertEquals(ExploreSheet.Premium(premium.title), vm.state.first { it.sheet != null }.sheet)
            vm.onDeck(premium.copy(openRound = "r5"))
            assertEquals(ExploreNav.Round("r5"), vm.nav.first())
            env.close()
        }

    @Test
    fun aFailedStartSaysWhy() =
        test {
            val decks =
                GameFixtures.newCouple
                    .fresh()
                    .decks
                    .map { it.copy(lastPlayedAt = Instant.EPOCH) }
            val env = env(GameFixtures.newCouple.copy(decks = decks))
            val vm = explore(env)
            val deck =
                vm.state
                    .first { it.explore != null }
                    .explore!!
                    .decks
                    .first { !it.premium }
            env.preferences.markGameIntroSeen(deck.typeKey)
            env.gamesSource.refuse = "start"
            env.gamesSource.refusal = IOException("offline")
            vm.onStart(deck)
            assertEquals(ExploreNotice.Offline, vm.state.first { it.notice != null }.notice)
            env.close()
        }

    @Test
    fun playLiveJoinsTheRoundThePartnerIsIn() =
        test {
            val env = env(GameFixtures.playing)
            val open =
                GameFixtures.playing.open
                    .first()
                    .id
            env.gamesRoom.places.value = listOf(GamePlace("partner", GamePlace.ROUND, open))
            val vm = explore(env)
            vm.state.first { it.partnerHere != null && it.explore != null }
            vm.onPlayLive()
            assertEquals(ExploreNav.Round(open), vm.nav.first())
            env.close()
        }

    @Test
    fun withoutInternetTheFirstTimeThereIsARetry() =
        test {
            val env = env(GameFixtures.newCouple)
            env.gamesSource.error = IOException("offline")
            val vm = explore(env)
            vm.state.first { it.failed }
            env.gamesSource.error = null
            vm.onRetry()
            assertTrue(!vm.state.first { it.explore != null }.failed)
            env.close()
        }

    @Test
    fun historyFiltersByType() =
        test {
            val env = env(GameFixtures.playing)
            env.gamesSource.pastRounds =
                GameHistory(rounds = listOf(GameFixtures.knowMe.card, GameFixtures.thisOrThat.card), hidden = 3)
            val vm = HistoryViewModel(null, env.games, env.gamePeople)
            backgroundScope.launch { vm.state.collect {} }
            assertEquals(3, vm.state.first { it.rounds.size == 2 }.hidden)
            vm.onFilter(GameType.ThisOrThat)
            assertEquals(
                "r4",
                vm.state
                    .first { it.rounds.size == 1 }
                    .rounds
                    .single()
                    .id,
            )
            env.close()
        }
}
