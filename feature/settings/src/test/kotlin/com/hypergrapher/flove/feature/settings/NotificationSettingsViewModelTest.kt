package com.hypergrapher.flove.feature.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.PushTypes
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Review M07 M4 and L5: saves are serialized and the server ends with the newest settings. */
@RunWith(RobolectricTestRunner::class)
class NotificationSettingsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun twoQuickTogglesEndWithBothChangesOnTheServer() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            val vm = NotificationSettingsViewModel(env.push)
            vm.state.first { it.loaded }

            vm.setType(PushTypes.PAIRED, false)
            vm.setType(PushTypes.NEW_DAY, false)
            advanceUntilIdle()

            assertEquals(false, env.pushSource.prefs.types[PushTypes.PAIRED])
            assertEquals(false, env.pushSource.prefs.types[PushTypes.NEW_DAY])
        }

    @Test
    fun quietHoursWithTheSameStartAndEndAreOff() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope)
            val vm = NotificationSettingsViewModel(env.push)
            vm.state.first { it.loaded }

            vm.setQuietHours(start = 600, end = 600)
            advanceUntilIdle()

            assertFalse(vm.state.value.prefs.quietHoursOn)
            assertEquals(null, env.pushSource.prefs.quietStart)
            assertEquals(null, env.pushSource.prefs.quietEnd)
        }
}
