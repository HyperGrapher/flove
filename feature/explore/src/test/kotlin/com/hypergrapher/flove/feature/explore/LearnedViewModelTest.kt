package com.hypergrapher.flove.feature.explore

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.games.Experiment
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.GrowFixtures
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class LearnedViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun open(
        prepare: (FeatureEnv) -> Unit = {},
        body: suspend TestScope.(LearnedViewModel, FeatureEnv) -> Unit,
    ) = runTest(main.dispatcher, timeout = 30.seconds) {
        val env = FeatureEnv(context, backgroundScope)
        env.coupleSource.snapshot = TEST_COUPLE
        env.couples.refresh()
        env.gamesSource.learned = GrowFixtures.learned
        prepare(env)
        val vm = LearnedViewModel(env.games, env.gamePeople)
        backgroundScope.launch { vm.state.collect {} }
        backgroundScope.launch { vm.whileOnScreen() }
        body(vm, env)
        env.close()
    }

    @Test
    fun aYesAnswersForBothOfUs() =
        open { vm, env ->
            vm.state.first { it.learned?.experiment != null }
            vm.onStatus(Experiment.STATUS_TRIED)
            vm.state.first { !it.busy && env.gamesSource.calls.any { c -> c.startsWith("experiment e1 tried") } }
        }

    @Test
    fun changingItOffersBothWishesAndStartsThePickedOne() =
        open { vm, env ->
            val wishes =
                vm.state
                    .first { it.learned != null }
                    .learned!!
                    .experiment!!
                    .wishes
            vm.onChoose(true)
            vm.state.first { it.choosing }
            vm.onPick(wishes[1])
            vm.state.first { !it.choosing }
            assertTrue(env.gamesSource.calls.any { it.startsWith("experiment g1 partner") })
        }

    @Test
    fun withoutInternetTheAnswerIsNotTakenAndSaysSo() =
        open { vm, env ->
            vm.state.first { it.learned != null }
            env.gamesSource.error = IOException("offline")
            vm.onStatus(Experiment.STATUS_TRIED)
            assertEquals(ExploreNotice.OfflineChange, vm.state.first { it.notice != null }.notice)
            vm.onNoticeShown()
            assertNull(vm.state.first { it.notice == null }.notice)
        }

    @Test
    fun aFirstLoadThatFailsCanBeTriedAgain() =
        open({ it.gamesSource.error = IOException("offline") }) { vm, env ->
            vm.state.first { it.failed }
            env.gamesSource.error = null
            vm.onRetry()
            assertEquals(
                18,
                vm.state
                    .first { it.learned != null }
                    .learned!!
                    .story.learned,
            )
        }
}
