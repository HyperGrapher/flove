package com.hypergrapher.flove.feature.settings

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.data.AppLanguage
import com.hypergrapher.flove.core.data.DeviceSettings
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.AccountInfo
import com.hypergrapher.flove.core.network.FloveBackendConfig
import com.hypergrapher.flove.core.testing.FakeAppLanguages
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import com.hypergrapher.flove.core.testing.TEST_ME
import com.hypergrapher.flove.core.ui.DevToolsEntry
import com.hypergrapher.flove.feature.auth.GoogleIdTokenProvider
import com.hypergrapher.flove.feature.auth.GoogleResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException
import java.time.LocalDate
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
class SettingsViewModelsTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private class FakeDevTools : DevToolsEntry {
        var opened = 0

        @Composable
        override fun Overlay() = Unit

        override fun open() {
            opened++
        }
    }

    private class FakeGoogle(
        var result: GoogleResult,
    ) : GoogleIdTokenProvider {
        override suspend fun request(
            context: Context,
            webClientId: String,
        ) = result
    }

    private suspend fun TestScope.paired(tester: Boolean = false): FeatureEnv {
        val env = FeatureEnv(context, backgroundScope, me = TEST_ME.copy(isTester = tester))
        env.coupleSource.snapshot = TEST_COUPLE
        env.auth.signsInAs = TEST_ME.id
        env.session.state.first { it is SessionState.SignedIn }
        env.profiles.refreshMe()
        env.couples.refresh()
        return env
    }

    private fun settings(
        env: FeatureEnv,
        languages: FakeAppLanguages = FakeAppLanguages(),
        tools: Set<DevToolsEntry> = emptySet(),
    ) = SettingsViewModel(env.profiles, env.couples, env.premium, env.session, env.signedUrls, languages, tools)

    @Test
    fun theDeveloperRowIsForTestersInBuildsWithTheTools() =
        runTest(main.dispatcher) {
            val tools = FakeDevTools()
            val tester = settings(paired(tester = true), tools = setOf(tools))
            assertTrue(tester.state.first { it.myName.isNotEmpty() }.developer)
            tester.openDevTools()
            assertEquals(1, tools.opened)

            assertFalse(settings(paired(tester = true)).state.first { it.myName.isNotEmpty() }.developer)
            assertFalse(
                settings(paired(tester = false), tools = setOf(tools)).state.first { it.myName.isNotEmpty() }.developer,
            )
        }

    /** Review H1: in set-up there is no couple yet, and a tester still gets the Developer row. */
    @Test
    fun aTesterWithoutACoupleSeesTheDeveloperRow() =
        runTest(main.dispatcher) {
            val env = FeatureEnv(context, backgroundScope, me = TEST_ME.copy(isTester = true, onboardingStep = 3))
            env.session.state.first { it is SessionState.SignedIn }
            env.profiles.refreshMe()
            val state = settings(env, tools = setOf(FakeDevTools())).state.first { it.myName.isNotEmpty() }
            assertTrue(state.developer)
            assertNull(state.couple)
        }

    @Test
    fun choosingALanguageAppliesItAndShowsIt() =
        runTest(main.dispatcher) {
            val languages = FakeAppLanguages()
            val vm = settings(paired(), languages)
            vm.chooseLanguage(AppLanguage.German)
            assertEquals(AppLanguage.German, languages.chosen)
            assertEquals(AppLanguage.German, vm.state.first { it.myName.isNotEmpty() }.language)
            vm.chooseLanguage(AppLanguage.System)
            assertEquals(AppLanguage.System, languages.chosen)
        }

    private val berlin =
        object : DeviceSettings {
            override val language = "en"
            override val timezoneId = "Europe/Istanbul"
        }

    @Test
    fun aNewDayStartWaitsForTheNextDayAndSaysSo() =
        runTest(main.dispatcher) {
            val env = paired()
            env.coupleSource.nextStart = env.clock.now().plusSeconds(3_600)
            val vm = CoupleSettingsViewModel(env.couples, env.profiles, env.coupleSettings, berlin, env.clock)
            assertEquals(
                "Europe/Istanbul",
                vm.state
                    .first { it.togetherSince != null }
                    .otherZone
                    ?.id,
            )

            vm.setDayStart(6 * 60)
            val changed = vm.state.first { it.from != null }
            assertEquals(6 * 60, changed.dayStart)

            vm.setTogetherSince(LocalDate.of(2024, 1, 2))
            assertEquals(LocalDate.of(2024, 1, 2), vm.state.first { it.togetherSince?.year == 2024 }.togetherSince)
        }

    @Test
    fun aFailedChangeKeepsTheOldValue() =
        runTest(main.dispatcher) {
            val env = paired()
            val vm = CoupleSettingsViewModel(env.couples, env.profiles, env.coupleSettings, berlin, env.clock)
            vm.state.first { it.togetherSince != null }
            env.coupleSource.error = IOException("offline")
            vm.setDayStart(60)
            val state = vm.state.first { it.error != null }
            assertEquals(0, state.dayStart)
            assertNull(state.from)
        }

    @Test
    fun unpairingNeedsTheNameAndEndsTheCouple() =
        runTest(main.dispatcher) {
            val env = paired()
            val vm = UnpairViewModel(env.profiles, env.pairing)
            vm.state.first { it.partnerName != null }
            vm.unpair()
            advanceUntilIdle()
            assertNotNull(env.couples.observe().first())

            vm.onType("deniz")
            assertTrue(vm.state.value.confirmed)
            env.coupleSource.snapshot = null
            vm.unpair()
            assertNull(env.couples.observe().first { it == null })
        }

    private fun idToken(subject: String): String {
        val body = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"sub":"$subject"}""".toByteArray())
        return "h.$body.s"
    }

    private fun deleting(
        env: FeatureEnv,
        google: FakeGoogle = FakeGoogle(GoogleResult.Cancelled),
    ) = DeleteAccountViewModel(env.account, env.couples, google, FloveBackendConfig("u", "k", "web"))

    @Test
    fun deletingTakesASignInAndTheLastQuestion() =
        runTest(main.dispatcher) {
            val env = paired()
            val vm = deleting(env)
            vm.delete()
            vm.toProof()
            assertTrue(vm.state.first { it.accountLoaded }.hasPassword)
            vm.delete()
            advanceUntilIdle()
            assertTrue(env.accountSource.calls.isEmpty())

            vm.onPassword("secret")
            vm.provePassword()
            vm.state.first { it.step == DeleteStep.Confirm }
            assertEquals("", vm.state.value.password)
            vm.delete()
            env.farewell.isPending.first { it }
            env.session.state.first { it == SessionState.SignedOut }
            assertEquals(listOf("delete"), env.accountSource.calls)
        }

    @Test
    fun aSignInThatIsTooOldAsksAgain() =
        runTest(main.dispatcher) {
            val env = paired()
            val vm = deleting(env)
            vm.toProof()
            vm.state.first { it.accountLoaded }
            vm.onPassword("secret")
            vm.provePassword()
            vm.state.first { it.step == DeleteStep.Confirm }
            env.accountSource.error = IllegalStateException("FLOVE:REAUTH_REQUIRED")
            vm.delete()
            assertEquals(FloveError.ReauthRequired, vm.state.first { it.step == DeleteStep.Prove }.error)
            assertFalse(env.farewell.isPending.value)
        }

    @Test
    fun anotherGoogleAccountIsRefusedBeforeItSignsIn() =
        runTest(main.dispatcher) {
            val env = paired()
            env.auth.accountInfo = AccountInfo("ada@example.test", hasPassword = false, googleId = "42")
            val google = FakeGoogle(GoogleResult.Success(idToken("43"), "nonce"))
            val vm = deleting(env, google)
            vm.toProof()
            vm.state.first { it.accountLoaded }
            vm.proveGoogle(context)
            assertEquals(FloveError.Forbidden, vm.state.value.error)
            assertEquals(DeleteStep.Prove, vm.state.value.step)

            google.result = GoogleResult.Success(idToken("42"), "nonce")
            vm.proveGoogle(context)
            assertEquals(DeleteStep.Confirm, vm.state.value.step)
        }

    @Test
    fun theExportIsAFileUntilSignOut() =
        runTest(main.dispatcher) {
            val env = paired()
            val files = ExportFiles(context)
            val vm = ExportViewModel(env.account, files, env.clock)
            vm.prepare()
            val file = vm.state.first { it.file != null }.file!!
            assertArrayEquals(env.accountSource.file, file.readBytes())
            files.onUserGone()
            assertFalse(file.exists())
        }

    @Test
    fun theLicenceListNamesFilesOrPages() {
        val licences = readLicences(context)
        assertTrue(licences.groups.size > 3)
        assertTrue(licences.groups.all { it.libraries.isNotEmpty() && (it.text.isNotEmpty() || it.url.isNotEmpty()) })
    }
}
