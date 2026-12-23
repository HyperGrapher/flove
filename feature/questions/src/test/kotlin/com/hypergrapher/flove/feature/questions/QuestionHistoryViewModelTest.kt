package com.hypergrapher.flove.feature.questions

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.HistoryDay
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class QuestionHistoryViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun days(count: Int) =
        (1..count).map { HistoryDay("set$it", LocalDate.of(2026, 12, 15).minusDays(it.toLong()), emptyList()) }

    private suspend fun TestScope.env(premium: Boolean): FeatureEnv {
        val env = FeatureEnv(context, backgroundScope)
        env.coupleSource.snapshot =
            TEST_COUPLE.copy(
                couple =
                    TEST_COUPLE.couple.copy(
                        premiumSource = if (premium) PremiumSource.Test else PremiumSource.None,
                    ),
            )
        env.couples.refresh()
        env.questionsSource.premium = premium
        return env
    }

    private fun vm(env: FeatureEnv) = QuestionHistoryViewModel(env.questions, env.premium, env.profiles)

    @Test
    fun aFreeCoupleNeverAsksTheServer() =
        runTest(main.dispatcher) {
            val env = env(premium = false)
            val vm = vm(env)
            val state = vm.state.first { !it.loading }
            assertFalse(state.premium.isPremium)
            assertTrue(state.days.isEmpty())
            assertEquals(null, state.error)
            env.close()
        }

    @Test
    fun aPremiumCoupleSeesTheNewestDaysFirst() =
        runTest(main.dispatcher) {
            val env = env(premium = true)
            env.questionsSource.historyDays = days(3)
            val state = vm(env).state.first { it.days.isNotEmpty() }
            assertEquals(listOf("set1", "set2", "set3"), state.days.map { it.setId })
            assertFalse(state.canLoadMore)
            env.close()
        }

    @Test
    fun aFullPageOffersMoreAndLoadMoreAppendsOlderDays() =
        runTest(main.dispatcher) {
            val env = env(premium = true)
            env.questionsSource.historyDays = days(20)
            val vm = vm(env)
            val first = vm.state.first { it.days.isNotEmpty() }
            assertEquals(14, first.days.size)
            assertTrue(first.canLoadMore)
            vm.loadMore()
            val all = vm.state.first { it.days.size == 20 }
            assertFalse(all.canLoadMore)
            env.close()
        }
}
