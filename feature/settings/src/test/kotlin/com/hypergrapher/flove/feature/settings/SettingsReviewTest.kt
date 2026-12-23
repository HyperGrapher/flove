package com.hypergrapher.flove.feature.settings

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.data.DeviceSettings
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import com.hypergrapher.flove.core.testing.TEST_ME
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
import java.io.File
import java.time.Instant

/** The fixes of the M17 review of 2026-12-23, named by finding. */
@RunWith(RobolectricTestRunner::class)
class SettingsReviewTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private val berlin =
        object : DeviceSettings {
            override val language = "en"
            override val timezoneId = "Europe/Berlin"
        }

    private suspend fun TestScope.paired(): FeatureEnv {
        val env = FeatureEnv(context, backgroundScope)
        env.coupleSource.snapshot = TEST_COUPLE
        env.auth.signsInAs = TEST_ME.id
        env.session.state.first { it is SessionState.SignedIn }
        env.profiles.refreshMe()
        env.couples.refresh()
        return env
    }

    private fun couple(env: FeatureEnv) =
        CoupleSettingsViewModel(env.couples, env.profiles, env.coupleSettings, berlin, env.clock)

    @Test
    fun h1_aTimeFromNoonOnIsNotSavedAndSaysSo() =
        runTest(main.dispatcher) {
            val env = paired()
            val vm = couple(env)
            vm.state.first { it.togetherSince != null }

            vm.setDayStart(22 * 60)
            val refused = vm.state.first { it.lateStart }
            assertEquals(0, refused.dayStart)
            vm.setDayStart(12 * 60)
            assertTrue(env.coupleSource.settingsCalls.isEmpty())

            vm.setDayStart(11 * 60 + 59)
            val saved = vm.state.first { it.from != null }
            assertFalse(saved.lateStart)
            assertEquals(11 * 60 + 59, saved.dayStart)
        }

    @Test
    fun l5_theDialMovesOnAndAWaitingChangeKeepsTheRunningDaysStart() =
        runTest(main.dispatcher) {
            val env = paired()
            // 18:00 in Berlin; the day started at 00:00 and the new start waits for tomorrow 06:00
            env.coupleSource.nextStart = Instant.parse("2026-12-17T05:00:00Z")
            val vm = couple(env)
            val watching = backgroundScope.launch { vm.state.collect {} }
            vm.state.first { it.togetherSince != null }
            assertNull(vm.state.value.litFrom)
            vm.setDayStart(6 * 60)
            val waiting = vm.state.first { it.from != null }
            assertEquals(18 * 60, waiting.now)
            assertEquals(0, waiting.litFrom)

            // nothing but the minute tick tells the page that time has passed
            env.clock.current = env.clock.current.plusSeconds(60)
            assertEquals(18 * 60 + 1, vm.state.first { it.now != 18 * 60 }.now)

            env.clock.current = Instant.parse("2026-12-17T05:00:00Z")
            val nextDay = vm.state.first { it.today.toString() == "2026-12-17" }
            assertNull(nextDay.litFrom)
            watching.cancel()
        }

    @Test
    fun l7_anExportThatCannotBeWrittenIsAnErrorNotACrash() =
        runTest(main.dispatcher) {
            val env = paired()
            // a cache "folder" that is a file: nothing can be written below it, as on a full phone
            val blocked = File(context.filesDir, "blocked").apply { writeText("x") }
            val full =
                object : ContextWrapper(context) {
                    override fun getCacheDir(): File = blocked
                }
            val vm = ExportViewModel(env.account, ExportFiles(full), env.clock)
            vm.prepare()
            val state = vm.state.first { !it.preparing && it.error != null }
            assertEquals(FloveError.Unknown, state.error)
            assertNull(state.file)
        }

    @Test
    fun l8_aPartnerWithABlankNameStillNeedsAWord() {
        assertFalse(SettingsLogic.confirms("", "  "))
        assertFalse(SettingsLogic.confirms("yes", ""))
        assertTrue(SettingsLogic.confirms(" Unpair ", "  "))
        assertTrue(SettingsLogic.confirms("trennen", " "))
        assertFalse(SettingsLogic.confirms("unpair", "Deniz"))
    }
}
