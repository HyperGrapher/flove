package com.hypergrapher.flove.feature.home

import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context =
        androidx.test.core.app.ApplicationProvider
            .getApplicationContext<android.content.Context>()

    @Test
    fun showsBothNamesAndTheDaysTogether() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.coupleSource.snapshot = TEST_COUPLE
            env.profiles.refreshMe()
            env.couples.refresh()
            val vm = HomeViewModel(env.profiles, env.couples, env.celebration, env.signedUrls, env.clock)
            val state =
                vm.state.first {
                    it.myName.isNotEmpty() && it.partnerName.isNotEmpty() &&
                        it.daysTogether != null
                }
            assertEquals("Ada", state.myName)
            assertEquals("Deniz", state.partnerName)
            assertEquals(TEST_COUPLE.couple.togetherSince, state.togetherSince)
            env.close()
        }
}
