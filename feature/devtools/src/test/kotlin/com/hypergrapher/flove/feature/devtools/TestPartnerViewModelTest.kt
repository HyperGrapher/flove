package com.hypergrapher.flove.feature.devtools

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import com.hypergrapher.flove.core.testing.TEST_ME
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

@RunWith(RobolectricTestRunner::class)
class TestPartnerViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context =
        androidx.test.core.app.ApplicationProvider
            .getApplicationContext<android.content.Context>()

    private fun TestScope.setUp(tester: Boolean = true): Pair<TestPartnerViewModel, FeatureEnv> {
        val env = FeatureEnv(context, backgroundScope)
        env.devPartnerSource.tester = tester
        // pairing the bot gives me a couple, deleting it takes the couple away (the fake backend of the couple data)
        env.devPartnerSource.onCreate = { env.coupleSource.snapshot = TEST_COUPLE }
        env.devPartnerSource.onRemove = { env.coupleSource.snapshot = null }
        return TestPartnerViewModel(env.devPartner, env.session, env.profiles, env.push) to env
    }

    @Test
    fun aTesterSeesTheScreenAndTheStatus() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            val state = vm.state.first { it.status != null }
            assertTrue(state.isTester)
            assertFalse(state.status!!.exists)
            env.close()
        }

    @Test
    fun anAccountThatIsNotATesterSeesNothing() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp(tester = false)
            // the server refused the status call: no button, no screen
            assertFalse(vm.state.value.isTester)
            assertNull(vm.state.value.status)
            env.close()
        }

    @Test
    fun theNewDayButtonSendsTodaysPushOnceAndSaysSo() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            vm.state.first { it.status != null }

            vm.newDayPush()
            assertEquals(TestPartnerMessage.NewDaySent, vm.state.first { it.message != null }.message)

            env.pushSource.newDayEmits = false
            vm.newDayPush()
            assertEquals(
                TestPartnerMessage.NewDayAlreadySent,
                vm.state.first { it.message != null && it.message != TestPartnerMessage.NewDaySent }.message,
            )
            env.close()
        }

    @Test
    fun anOfflineStartHidesTheButtonUntilTheServerAnswers() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            env.devPartnerSource.error = java.io.IOException("offline")
            val vm = TestPartnerViewModel(env.devPartner, env.session, env.profiles, env.push)
            assertFalse(vm.state.value.isTester)
            env.devPartnerSource.error = null
            vm.refresh()
            assertTrue(vm.state.first { it.isTester }.isTester)
            env.close()
        }

    /** Review M2: a tester by profile gets in without the server, and reads why the test partner is missing. */
    @Test
    fun aTesterWithoutAConnectionIsStillATester() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope, me = TEST_ME.copy(isTester = true))
            env.profiles.refreshMe()
            env.devPartnerSource.error = java.io.IOException("offline")
            val vm = TestPartnerViewModel(env.devPartner, env.session, env.profiles, env.push)

            val offline = vm.state.first { it.isTester && it.unavailable != null }
            assertEquals(FloveError.Network, offline.unavailable)
            assertNull(offline.status)

            env.devPartnerSource.error = null
            vm.refresh()
            assertNull(vm.state.first { it.status != null }.unavailable)
            env.close()
        }

    /** Review M2: the server says no (no dev environment row): DevTools stays open and says so. */
    @Test
    fun aTesterTheServerRefusesReadsWhy() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope, me = TEST_ME.copy(isTester = true))
            env.profiles.refreshMe()
            env.devPartnerSource.tester = false
            val vm = TestPartnerViewModel(env.devPartner, env.session, env.profiles, env.push)

            val state = vm.state.first { it.isTester && it.unavailable != null }
            assertEquals(FloveError.Forbidden, state.unavailable)
            env.close()
        }

    @Test
    fun creatingPairsUsAndTheAppSeesTheCouple() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            vm.state.first { it.status != null }
            vm.create()
            val state = vm.state.first { it.message != null }
            assertEquals(TestPartnerMessage.Created, state.message)
            assertTrue(state.status!!.paired)
            assertNotNull(env.couples.observe().first { it != null })
            env.close()
        }

    @Test
    fun anActionShowsItsResult() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            vm.state.first { it.status != null }
            vm.create()
            vm.state.first { it.message == TestPartnerMessage.Created }
            vm.act("ping")
            val state = vm.state.first { it.message is TestPartnerMessage.Acted }
            assertEquals(TestPartnerMessage.Acted("ping", "ok"), state.message)
            env.close()
        }

    @Test
    fun doEverythingReportsHowManyThingsItDid() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            env.devPartnerSource.pending = listOf("answer_daily", "respond_pending")
            vm.state.first { it.status != null }
            vm.create()
            vm.state.first { it.message == TestPartnerMessage.Created }
            vm.doEverything()
            assertEquals(TestPartnerMessage.Everything(2), vm.state.first { it.message is TestPartnerMessage.Everything }.message)
            env.close()
        }

    @Test
    fun actingWithoutAPartnerShowsAnError() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            vm.state.first { it.status != null }
            vm.act("ping")
            val state = vm.state.first { it.message != null }
            assertEquals(TestPartnerMessage.Failed(FloveError.NotFound), state.message)
            env.close()
        }

    @Test
    fun removingAsksFirstThenUnpairsAndDeletes() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            vm.state.first { it.status != null }
            vm.create()
            vm.state.first { it.message == TestPartnerMessage.Created }
            vm.askRemove()
            assertTrue(vm.state.value.confirmRemove)
            vm.cancelRemove()
            assertFalse(vm.state.value.confirmRemove)
            assertTrue(env.devPartnerSource.exists)

            vm.askRemove()
            vm.remove()
            val state = vm.state.first { it.message == TestPartnerMessage.Removed }
            assertFalse(state.status!!.exists)
            assertFalse(state.confirmRemove)
            assertNull(env.couples.observe().first { it == null })
            env.close()
        }

    @Test
    fun aSecondCreateWhilePairedIsRefusedWithAMessage() =
        runTest(main.dispatcher) {
            val (vm, env) = setUp()
            vm.state.first { it.status != null }
            vm.create()
            vm.state.first { it.message == TestPartnerMessage.Created }
            vm.create()
            val state = vm.state.first { it.message is TestPartnerMessage.Failed }
            assertEquals(TestPartnerMessage.Failed(FloveError.AlreadyPaired), state.message)
            env.close()
        }

    @Test
    fun signingOutHidesEverything() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope, signedIn = false)
            val vm = TestPartnerViewModel(env.devPartner, env.session, env.profiles, env.push)
            assertFalse(vm.state.value.isTester)
            assertTrue(env.devPartnerSource.calls.isEmpty())
            env.close()
        }
}
