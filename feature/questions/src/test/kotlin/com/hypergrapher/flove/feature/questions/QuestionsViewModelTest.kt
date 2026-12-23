package com.hypergrapher.flove.feature.questions

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.model.feed.PendingDayRule
import com.hypergrapher.flove.core.network.FloveServerException
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import com.hypergrapher.flove.core.designsystem.R as DesignR

@RunWith(RobolectricTestRunner::class)
class QuestionsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context =
        androidx.test.core.app.ApplicationProvider
            .getApplicationContext<android.content.Context>()

    private suspend fun TestScope.env(): FeatureEnv {
        val env = FeatureEnv(context, backgroundScope)
        env.coupleSource.snapshot = TEST_COUPLE
        env.profiles.refreshMe()
        env.couples.refresh()
        return env
    }

    private fun vm(env: FeatureEnv) =
        QuestionsViewModel(env.questions, env.profiles, env.couples, env.signedUrls, env.clock)

    @Test
    fun loadsTodaysSetAndOpensTheFirstQuestion() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = vm(env)
            val state = vm.state.first { it.set != null }
            assertEquals(4, state.total)
            assertEquals(1, state.expanded)
            assertEquals("Deniz", state.partnerName)
            assertFalse(state.loading)
        }

    // review M17 L1: on the day of a change the header names the time the next set really comes
    @Test
    fun l1_whileADayStartWaitsTheHeaderSaysWhenTheNextSetComes() =
        runTest(main.dispatcher) {
            val env = env()
            val couple = TEST_COUPLE.couple
            env.coupleSource.snapshot =
                TEST_COUPLE.copy(
                    couple =
                        couple.copy(
                            dayStart = 3 * 60,
                            pending =
                                PendingDayRule(
                                    ZoneId.of("Europe/Berlin"),
                                    6 * 60,
                                    Instant.parse("2026-12-17T05:00:00Z"),
                                    LocalDate.of(2026, 12, 16),
                                ),
                        ),
                )
            env.couples.refresh()
            val state = vm(env).state.first { it.set != null && it.dayStartMinutes != 0 }
            assertEquals(6 * 60, state.dayStartMinutes)
        }

    @Test
    fun answeringOpensTheNextCardAndMarksTheQuestionAnswered() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = vm(env)
            vm.state.first { it.set != null }
            val first =
                vm.state.value.set!!
                    .items
                    .first()
            vm.onChoice(first.itemId, 1)
            vm.onSubmit(first)
            val state =
                vm.state.first { s ->
                    s.set
                        ?.items
                        ?.first()
                        ?.mine == true && s.submitting.isEmpty()
                }
            assertEquals(2, state.expanded)
            assertEquals(1, state.myCount)
            assertTrue(env.questionsSource.calls.contains("submit:q1"))
        }

    @Test
    fun aSubmitNeedsAChoiceOrText() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = vm(env)
            vm.state.first { it.set != null }
            val write =
                vm.state.value.set!!
                    .items
                    .last()
            vm.onSubmit(write)
            vm.onText(write.itemId, "   ")
            vm.onSubmit(write)
            assertTrue(env.questionsSource.calls.none { it.startsWith("submit:") })
            vm.onText(write.itemId, "Dinner together")
            vm.onSubmit(write)
            // the call is made after the optimistic write, so wait until the submit has finished
            vm.state.first { s ->
                s.submitting.isEmpty() &&
                    s.set
                        ?.items
                        ?.last()
                        ?.mine == true
            }
            assertTrue(env.questionsSource.calls.contains("submit:q4"))
        }

    @Test
    fun aRefusedAnswerIsUndoneAndTheCardStaysOpenWithTheError() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = vm(env)
            vm.state.first { it.set != null }
            env.questionsSource.submitError = FloveServerException("ALREADY_ANSWERED")
            val first =
                vm.state.value.set!!
                    .items
                    .first()
            vm.onChoice(first.itemId, 0)
            vm.onSubmit(first)
            val state =
                vm.state.first {
                    it.errors.isNotEmpty() && it.submitting.isEmpty() &&
                        it.set
                            ?.items
                            ?.first()
                            ?.mine == false
                }
            assertEquals(FloveError.AlreadyAnswered, state.errors[first.itemId])
            assertFalse(
                state.set!!
                    .items
                    .first()
                    .mine,
            )
            assertEquals(1, state.expanded)
        }

    @Test
    fun anOpenCardShowsThatMyPartnerAnsweredWithoutTheAnswer() =
        runTest(main.dispatcher) {
            val env = env()
            env.questionsSource.partnerAnswers("q1", choice = 2)
            val vm = vm(env)
            val state = vm.state.first { it.set != null }
            val item = state.set!!.items.first()
            assertTrue(item.theirs)
            assertFalse(item.mine)
            assertEquals(1, state.partnerCount)
        }

    @Test
    fun aFailedFirstLoadShowsTheRetryState() =
        runTest(main.dispatcher) {
            val env = env()
            env.questionsSource.error = FloveServerException("INVALID")
            val vm = vm(env)
            val state = vm.state.first { it.loadFailed }
            assertNull(state.set)
            // review M19 L7: the server refused, so the page doesn't blame the connection
            assertEquals(DesignR.string.error_generic, loadErrorText(state.loadError!!))
            env.questionsSource.error = null
            vm.refresh()
            assertNotNull(vm.state.first { it.set != null }.set)
        }

    // review M19 L7
    @Test
    fun aLoadWithoutAConnectionSaysSo() =
        runTest(main.dispatcher) {
            val env = env()
            env.questionsSource.error = java.io.IOException("offline")
            val vm = vm(env)
            val state = vm.state.first { it.loadFailed }
            assertEquals(FloveError.Network, state.loadError)
            assertEquals(DesignR.string.error_network, loadErrorText(FloveError.Network))
        }

    @Test
    fun pickingACardExpandsIt() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = vm(env)
            vm.state.first { it.set != null }
            vm.onExpand(3)
            assertEquals(3, vm.state.first { it.expanded == 3 }.expanded)
        }
}
