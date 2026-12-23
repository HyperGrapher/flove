package com.hypergrapher.flove.feature.extras

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.games.BucketFilter
import com.hypergrapher.flove.core.model.games.CheckInValue
import com.hypergrapher.flove.core.model.games.DateIdea
import com.hypergrapher.flove.core.model.games.DateIdeas
import com.hypergrapher.flove.core.testing.ExtrasFixtures
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.GameFixtures
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.CompletableDeferred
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
import kotlin.time.Duration.Companion.seconds

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExtrasViewModelsTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun test(body: suspend TestScope.(FeatureEnv) -> Unit) =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.couples.refresh()
            env.extrasSource.current = ExtrasFixtures.empty
            body(env)
            env.close()
        }

    private fun TestScope.checkIn(env: FeatureEnv): CheckInViewModel {
        val vm = CheckInViewModel(null, null, env.extras, env.feed, env.gamePeople)
        backgroundScope.launch { vm.state.collect {} }
        backgroundScope.launch { vm.whileOnScreen() }
        return vm
    }

    private suspend fun CheckInViewModel.on(page: CheckInPage) = state.first { it.page == page }

    @Test
    fun iAnswerFinishAndWait() =
        test { env ->
            env.extrasSource.checkIn = ExtrasFixtures.fresh
            val vm = checkIn(env)
            vm.on(CheckInPage.Intro)
            vm.onStart()
            assertFalse(vm.on(CheckInPage.Answer).canFinish)
            listOf("connected", "heard", "fun").forEach { vm.onAnswer(it, CheckInValue(n = 4)) }
            // the experiment needs an answer too, the words do not
            assertFalse(vm.state.first { it.answers.size == 3 }.canFinish)
            vm.onAnswer("experiment", CheckInValue(tried = CheckInValue.YES))
            vm.state.first { it.canFinish }
            vm.onFinish()
            vm.on(CheckInPage.Waiting)
        }

    @Test
    fun theSecondOneOpensItAndSeesBoth() =
        test { env ->
            env.extrasSource.checkIn = ExtrasFixtures.plain.copy(partnerDoneAt = GameFixtures.now)
            val vm = checkIn(env)
            vm.on(CheckInPage.Intro)
            vm.onStart()
            vm.on(CheckInPage.Answer)
            listOf("connected", "heard", "fun").forEach { vm.onAnswer(it, CheckInValue(n = 5)) }
            vm.state.first { it.canFinish }
            vm.onFinish()
            vm.on(CheckInPage.Opened)
            vm.onSee()
            vm.on(CheckInPage.Reveal)
            vm.onSeen()
            vm.state.first { it.checkIn?.revealed == true }
            assertEquals(CheckInPage.Reveal, vm.state.value.page)
        }

    private fun TestScope.dates(env: FeatureEnv): DateIdeasViewModel {
        env.extrasSource.ideas = DateIdeas(ExtrasFixtures.ideas)
        val vm = DateIdeasViewModel(false, env.extras, env.gamePeople)
        backgroundScope.launch { vm.state.collect {} }
        backgroundScope.launch { vm.whileOnScreen() }
        return vm
    }

    @Test
    fun onlyASharedYesIsAMatch() =
        test { env ->
            env.extrasSource.partnerYes += setOf("i1", "i2")
            val vm = dates(env)
            assertEquals(
                "i1",
                vm.state
                    .first { it.top != null }
                    .top
                    ?.id,
            )
            vm.onVote(DateIdea.MAYBE)
            vm.state.first { it.top?.id == "i2" }
            assertEquals(null, vm.state.value.match)
            vm.onVote(DateIdea.YES)
            assertEquals(
                "i2",
                vm.state
                    .first { it.match != null }
                    .match
                    ?.id,
            )
        }

    @Test
    fun aVoteThatDidNotArrivePutsTheCardBack() =
        test { env ->
            val vm = dates(env)
            vm.state.first { it.top != null }
            env.extrasSource.error = IOException("offline")
            vm.onVote(DateIdea.YES)
            val state = vm.state.first { it.notice != null }
            assertEquals("i1", state.top?.id)
            assertEquals(ExtrasNotice.Offline, state.notice)
        }

    @Test
    fun theCupNeedsEveryWayAndCanBeTakenAgain() =
        test { env ->
            val vm = CupViewModel(SavedStateHandle(), env.extras, env.gamePeople)
            backgroundScope.launch { vm.state.collect {} }
            vm.whileOnScreen()
            val ways = vm.state.first { it.ways != null }.ways!!
            ways.dropLast(1).forEach { vm.onRate(it.key, 3) }
            vm.onSave()
            assertFalse("cup" in env.extrasSource.calls)
            vm.onRate(ways.last().key, 0)
            vm.state.first { it.complete }
            vm.onSave()
            val done = vm.state.first { it.cup.mine != null && !it.rating }
            assertEquals(ways.take(3).map { it.key }, done.cup.mine?.top3)
            vm.onRetake()
            assertTrue(
                vm.state
                    .first { it.rating }
                    .scores
                    .isEmpty(),
            )
        }

    // review M19 L11 (D-267)
    @Test
    fun theSheetStaysWhileTheSaveRunsAndARetakeStaysOpen() =
        test { env ->
            val vm = CupViewModel(SavedStateHandle(), env.extras, env.gamePeople)
            backgroundScope.launch { vm.state.collect {} }
            vm.whileOnScreen()
            val ways = vm.state.first { it.ways != null }.ways!!
            ways.forEach { vm.onRate(it.key, 3) }
            vm.state.first { it.complete }
            val held = CompletableDeferred<Unit>()
            env.extrasSource.holdCup = held
            vm.onSave()
            // the saved cup is there already (another read brought it) while the save is still running
            vm.onRetry()
            val running = vm.state.first { it.cup.mine != null }
            assertTrue(running.busy)
            assertTrue(running.rating)

            held.complete(Unit)
            vm.state.first { !it.busy && !it.rating }
            vm.onRetake()
            val again = vm.state.first { it.rating }
            assertTrue(again.scores.isEmpty())
            assertFalse(again.busy)
        }

    @Test
    fun anItemIAddClearsTheFieldAndIsNotHidden() =
        test { env ->
            val vm = BucketListViewModel(SavedStateHandle(), env.extras, env.gamePeople)
            backgroundScope.launch { vm.state.collect {} }
            vm.whileOnScreen()
            vm.state.first { it.items != null }
            vm.onFilter(BucketFilter.Done)
            vm.onText("Northern\nlights")
            vm.onAdd()
            val state = vm.state.first { !it.items.isNullOrEmpty() && it.text.isEmpty() }
            assertEquals("Northern lights", state.items?.single()?.title)
            vm.state.first { it.filter == BucketFilter.All }
        }

    // review M16 H1
    @Test
    fun lastWeeksCheckInCanStillBeFinished() =
        test { env ->
            val late =
                ExtrasFixtures.plain.copy(
                    id = "late",
                    partnerDoneAt = GameFixtures.now,
                    lateUntil = GameFixtures.now.plusSeconds(60),
                )
            env.extrasSource.checkIn = late
            env.extrasSource.current = ExtrasFixtures.empty.copy(lateCheckin = late)
            val vm = checkIn(env)
            assertEquals("late", vm.on(CheckInPage.Intro).checkIn?.id)
            vm.onStart()
            vm.on(CheckInPage.Answer)
            // this week's was not started instead
            assertFalse("start check-in" in env.extrasSource.calls)
        }

    // review M16 H1
    @Test
    fun aWeekThatIsOverSaysSoAndMovesOn() =
        test { env ->
            env.extrasSource.checkIn = ExtrasFixtures.plain
            val vm = checkIn(env)
            vm.on(CheckInPage.Intro)
            vm.onStart()
            vm.on(CheckInPage.Answer)
            listOf("connected", "heard", "fun").forEach { vm.onAnswer(it, CheckInValue(n = 4)) }
            vm.state.first { it.canFinish }
            env.extrasSource.current = ExtrasFixtures.empty
            env.extrasSource.finishError = IllegalStateException("FLOVE:EXPIRED")
            vm.onFinish()
            vm.state.first { it.notice == ExtrasNotice.WeekOver }
            assertTrue(vm.on(CheckInPage.Intro).answers.isEmpty())
        }

    // review M16 M1
    @Test
    fun aQuestionThatIsNewIsShown() =
        test { env ->
            env.extrasSource.checkIn = ExtrasFixtures.plain
            val vm = checkIn(env)
            vm.on(CheckInPage.Intro)
            vm.onStart()
            vm.on(CheckInPage.Answer)
            listOf("connected", "heard", "fun").forEach { vm.onAnswer(it, CheckInValue(n = 4)) }
            vm.state.first { it.canFinish }
            env.extrasSource.checkIn = ExtrasFixtures.fresh
            env.extrasSource.finishError = IllegalStateException("FLOVE:INVALID:unanswered")
            vm.onFinish()
            val state = vm.state.first { it.missing != null }
            assertEquals("experiment", state.missing)
            assertEquals(ExtrasNotice.Questions, state.notice)
            assertEquals(3, state.answers.size)
        }

    // review M16 L6
    @Test
    fun wordsWaitForAPauseButNotForFinish() =
        test { env ->
            env.extrasSource.checkIn = ExtrasFixtures.plain
            val vm = checkIn(env)
            vm.on(CheckInPage.Intro)
            vm.onStart()
            vm.on(CheckInPage.Answer)
            listOf("connected", "heard", "fun").forEach { vm.onAnswer(it, CheckInValue(n = 4)) }
            vm.state.first { it.canFinish }
            vm.onWords("moment", "The")
            vm.onWords("moment", "The call ")
            assertFalse("moment" in vm.state.value.answers)
            vm.onFinish()
            val sent = vm.on(CheckInPage.Waiting).checkIn!!
            assertEquals(
                "The call",
                sent.cards
                    .first { it.question.key == "moment" }
                    .mine
                    ?.text,
            )
        }

    // review M16 M4
    @Test
    fun aMatchTheOtherCompletedIsShownOnce() =
        test { env ->
            val vm = dates(env)
            vm.state.first { it.top != null && it.extras != null }
            assertEquals(null, vm.state.value.match)
            env.extrasSource.match("i2")
            env.extras.onSync()
            assertEquals(
                "i2",
                vm.state
                    .first { it.match != null }
                    .match
                    ?.id,
            )
            vm.onMatchSeen()
            vm.state.first { it.match == null }
            // not again on another visit
            val again = dates(env)
            again.state.first { it.top != null && it.matches.isNotEmpty() }
            assertEquals(null, again.state.value.match)
        }
}
