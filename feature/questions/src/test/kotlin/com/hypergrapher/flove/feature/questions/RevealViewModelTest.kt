package com.hypergrapher.flove.feature.questions

import androidx.lifecycle.SavedStateHandle
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RevealViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context =
        androidx.test.core.app.ApplicationProvider
            .getApplicationContext<android.content.Context>()

    /** The set is in Room and I answered question 1 (index [mineChoice]); my partner is set up by the test. */
    private suspend fun TestScope.env(mineChoice: Int? = 1): FeatureEnv {
        val env = FeatureEnv(context, backgroundScope)
        env.coupleSource.snapshot = TEST_COUPLE
        env.profiles.refreshMe()
        env.couples.refresh()
        if (mineChoice != null) env.questionsSource.submitAnswer("set1", "q1", mineChoice, null)
        env.questions.refreshToday()
        return env
    }

    private fun vm(env: FeatureEnv) =
        RevealViewModel("item1", SavedStateHandle(), env.questions, env.profiles, env.session, env.signedUrls, env.feed)

    @Test
    fun showsBothAnswersAndAMatchWhenTheyAreTheSame() =
        runTest(main.dispatcher) {
            val env = env(mineChoice = 1)
            env.questionsSource.partnerAnswers("q1", choice = 1)
            val state = vm(env).state.first { it.theirs != null && it.mine != null }
            assertEquals(1, state.mine?.choice)
            assertEquals(1, state.theirs?.choice)
            assertEquals(true, state.matched)
            assertEquals("Deniz", state.partnerName)
        }

    @Test
    fun differentChoicesAreNoMatch() =
        runTest(main.dispatcher) {
            val env = env(mineChoice = 0)
            env.questionsSource.partnerAnswers("q1", choice = 2)
            val state = vm(env).state.first { it.theirs != null && it.mine != null }
            assertEquals(false, state.matched)
        }

    @Test
    fun writeAnswersAreShownButNeverMatched() =
        runTest(main.dispatcher) {
            val env = env(mineChoice = null)
            env.questionsSource.submitAnswer("set1", "q4", null, "my words")
            env.questionsSource.partnerAnswers("q4", text = "your words")
            env.questions.refreshToday()
            val vm =
                RevealViewModel(
                    "item4",
                    SavedStateHandle(),
                    env.questions,
                    env.profiles,
                    env.session,
                    env.signedUrls,
                    env.feed,
                )
            val state = vm.state.first { it.theirs != null && it.mine != null }
            assertNull(state.matched)
            assertEquals("your words", state.theirs?.text)
        }

    @Test
    fun myPartnersAnswerIsMissingUntilTheyAnswer() =
        runTest(main.dispatcher) {
            val env = env()
            val state = vm(env).state.first { it.mine != null }
            assertNull(state.theirs)
            assertNull(state.matched)
        }

    @Test
    fun sendingAMessageAddsItToTheThread() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = vm(env)
            vm.state.first { it.item != null }
            vm.onDraft("  Same here!  ")
            vm.onSend()
            val state = vm.state.first { it.messages.isNotEmpty() && it.draft.isEmpty() }
            assertEquals("Same here!", state.messages.single().body)
            assertEquals("", state.draft)
            assertEquals(state.myId, state.messages.single().authorId)
        }

    @Test
    fun aBlankMessageIsNotSent() =
        runTest(main.dispatcher) {
            val env = env()
            val vm = vm(env)
            vm.state.first { it.item != null }
            vm.onDraft("   ")
            vm.onSend()
            assertTrue(env.questionsSource.calls.none { it.startsWith("post:") })
        }

    @Test
    fun theMatchCelebrationPlaysOnceForAQuestion() =
        runTest(main.dispatcher) {
            val env = env(mineChoice = 1)
            env.questionsSource.partnerAnswers("q1", choice = 1)
            val first = vm(env)
            assertEquals(1, first.state.first { it.burst > 0 }.burst)
            // coming back later: the hearts do not burst again
            val second = vm(env)
            second.state.first { it.matched == true }
            assertFalse(second.state.value.burst > 0)
        }

    // Review M08 H3: a question this phone never loaded is fetched by id instead of leaving a blank screen.
    @Test
    fun anItemThatIsNotCachedIsFetchedById() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.profiles.refreshMe()
            env.couples.refresh()
            val state = vm(env).state.first { it.item != null }
            assertEquals("item1", state.item?.itemId)
            assertFalse(state.unavailable)
            env.close()
        }

    // review design polish L3
    @Test
    fun aRevealOfTheFinishedSetCountsAsAnswersOpened() =
        runTest(main.dispatcher) {
            val env = env()
            listOf("q2", "q3", "q4").forEach { env.questionsSource.submitAnswer("set1", it, 1, null) }
            listOf("q1", "q2", "q3", "q4").forEach { env.questionsSource.partnerAnswers(it, choice = 1) }
            env.questions.refreshToday()
            vm(env)
            assertEquals("set1", env.questions.openedAnswers.first { it != null })
            env.close()
        }

    // review design polish L3: there are answers still to come
    @Test
    fun aRevealBeforeTheSetIsFinishedDoesNotCount() =
        runTest(main.dispatcher) {
            val env = env()
            env.questionsSource.partnerAnswers("q1", choice = 1)
            env.questions.refreshToday()
            vm(env).state.first { it.openedWith != null }
            assertNull(env.questions.openedAnswers.first())
            env.close()
        }

    @Test
    fun anItemTheServerDoesNotKnowIsUnavailableNotBlank() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.profiles.refreshMe()
            env.couples.refresh()
            val vm =
                RevealViewModel(
                    "gone",
                    SavedStateHandle(),
                    env.questions,
                    env.profiles,
                    env.session,
                    env.signedUrls,
                    env.feed,
                )
            val state = vm.state.first { it.unavailable }
            assertNull(state.item)
            assertFalse(state.loadFailed)
            env.close()
        }

    @Test
    fun anOfflinePhoneCanTryAgain() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.profiles.refreshMe()
            env.couples.refresh()
            env.questionsSource.error = java.io.IOException("offline")
            val vm = vm(env)
            assertTrue(vm.state.first { it.loadFailed }.loadFailed)
            env.questionsSource.error = null
            vm.retry()
            assertEquals(
                "item1",
                vm.state
                    .first { it.item != null }
                    .item
                    ?.itemId,
            )
            env.close()
        }
}
