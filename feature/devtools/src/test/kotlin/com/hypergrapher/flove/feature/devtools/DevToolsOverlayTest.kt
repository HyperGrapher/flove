package com.hypergrapher.flove.feature.devtools

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.network.FloveBackendConfig
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_ME
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Review L3 and M2: the real overlay, asked through `open()` as Settings does; the only way into DevTools. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class DevToolsOverlayTest {
    @get:Rule(order = 0)
    val main = MainDispatcherRule()

    @get:Rule(order = 1)
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun openAsked(
        tester: Boolean,
        offline: Boolean = false,
    ) {
        val env = FeatureEnv(context, TestScope(UnconfinedTestDispatcher()), me = TEST_ME.copy(isTester = tester))
        env.devPartnerSource.tester = tester
        if (offline) env.devPartnerSource.error = java.io.IOException("offline")
        runBlocking { env.profiles.refreshMe() }
        val partner = TestPartnerViewModel(env.devPartner, env.session, env.profiles, env.push)
        if (tester) runBlocking { partner.state.first { it.isTester } }
        val config = FloveBackendConfig(url = "https://abc.example.test", publishableKey = "k")
        val devTools = DevToolsViewModel(env.premium, config, env.push, FakeTokenStatus())
        val entry = DevToolsOverlayEntry()
        rule.setContent { FloveTheme { entry.Overlay(partner) { devTools } } }
        rule.waitForIdle()
        entry.open()
        rule.waitForIdle()
    }

    private val title get() = context.getString(R.string.devtools_title)

    @Test
    fun aTesterGetsDevTools() {
        openAsked(tester = true)
        rule.onNodeWithText(title).assertIsDisplayed()
    }

    @Test
    fun aTesterWithoutAConnectionGetsDevTools() {
        openAsked(tester = true, offline = true)
        rule.onNodeWithText(title).assertIsDisplayed()
    }

    @Test
    fun nobodyElseGetsAnything() {
        openAsked(tester = false)
        rule.onNodeWithText(title).assertDoesNotExist()
    }
}
