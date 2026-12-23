package com.hypergrapher.flove.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.FloveSheetSurface
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.NotificationPrefs
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.HiddenEvent
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Settings and every page under it (M17), on the modern phone in English and the small one in German. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SettingsScreenshotTest(
    @Suppress("UNUSED_PARAMETER") name: String,
    private val device: FloveDevice,
    private val locale: FloveLocale,
) {
    @get:Rule val rule = createComposeRule()

    private val berlin = ZoneId.of("Europe/Berlin")
    private val couple = CoupleUi("Deniz", togetherSince = LocalDate.of(2025, 10, 30), zone = berlin)

    private fun shoot(
        name: String,
        scrollToEnd: Boolean = false,
        content: @Composable () -> Unit,
    ) = rule.captureScreen(name, device, locale, scrollToEnd = scrollToEnd, settleMillis = SETTLE_MILLIS) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { content() }
    }

    private fun main(
        name: String,
        state: SettingsUiState,
        scrollToEnd: Boolean = false,
    ) = shoot("Settings_$name", scrollToEnd) { SettingsContent(state, "Flove 2.0.0 (412)", SettingsActions()) }

    @Test fun main() = main("Main", SettingsUiState("Ada", couple = couple))

    @Test fun mainEnd() = main("MainEnd", SettingsUiState("Ada", couple = couple), scrollToEnd = true)

    @Test fun tester() =
        main("TesterEnd", SettingsUiState("Ada", couple = couple, premium = true, developer = true), scrollToEnd = true)

    @Test fun unpaired() = main("Unpaired", SettingsUiState("Ada"))

    @Test fun signOut() =
        shoot("Settings_SignOut") {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                FloveSheetSurface { SignOutContent(false, {}, {}) }
            }
        }

    @Test fun notifications() =
        shoot("Notifications_Settings") {
            NotificationSettingsContent(
                state =
                    NotificationSettingsUi(
                        loaded = true,
                        prefs =
                            NotificationPrefs(
                                types = mapOf("thread_message" to false),
                                quietStart = 22 * 60,
                                quietEnd = 7 * 60,
                                ritualReminder = 21 * 60,
                            ),
                    ),
                allowed = device == FloveDevice.Modern,
                onBack = {},
                onSetType = { _, _ -> },
                onSetQuietHours = { _, _ -> },
                onSetRitualReminder = {},
            )
        }

    @Test fun profile() =
        shoot("Settings_Profile") {
            ProfileEditContent(
                ProfileEditUi(
                    loaded = true,
                    name = "Ada",
                    birthday = LocalDate.of(1998, 3, 14),
                    email = "ada@example.test",
                ),
                ProfileEditActions(),
            )
        }

    @Test fun profileProblem() =
        shoot("Settings_ProfileProblem") {
            ProfileEditContent(
                ProfileEditUi(loaded = true, nameEmpty = true, photoUnreadable = true, error = FloveError.Network),
                ProfileEditActions(),
            )
        }

    private val rule6 =
        CoupleSettingsUi(
            partnerName = "Deniz",
            today = LocalDate.of(2026, 12, 23),
            togetherSince = LocalDate.of(2025, 10, 30),
            zone = berlin,
            now = 15 * 60 + 20,
        )

    @Test fun couple() = shoot("Settings_Couple") { CoupleSettingsContent(rule6, CoupleSettingsActions()) }

    @Test fun coupleChanged() =
        shoot("Settings_CoupleChanged") {
            CoupleSettingsContent(
                rule6.copy(
                    dayStart = 6 * 60,
                    from = Instant.parse("2026-12-24T05:00:00Z"),
                    otherZone = ZoneId.of("Europe/Istanbul"),
                ),
                CoupleSettingsActions(),
            )
        }

    @Test fun coupleTooLate() =
        shoot("Settings_CoupleTooLate", scrollToEnd = true) {
            CoupleSettingsContent(rule6.copy(lateStart = true), CoupleSettingsActions())
        }

    private val hidden =
        listOf(
            HiddenEvent("1", EventKind.Birthday, "Deniz", "partner", LocalDate.of(1997, 7, 2)),
            HiddenEvent("2", EventKind.Anniversary, "Anniversary", null, LocalDate.of(2025, 10, 30)),
        )

    @Test fun hidden() = shoot("Settings_Hidden") { HiddenEventsContent(HiddenEventsUi(hidden), {}, {}, {}) }

    @Test fun hiddenNone() =
        shoot(
            "Settings_HiddenNone",
        ) { HiddenEventsContent(HiddenEventsUi(emptyList()), {}, {}, {}) }

    @Test fun export() = shoot("Settings_Export") { ExportContent(ExportUi(), ExportActions()) }

    @Test fun exportReady() =
        shoot("Settings_ExportReady") {
            ExportContent(
                ExportUi(file = File("flove-export-2026-12-23.json"), sizeBytes = 184_320),
                ExportActions(),
            )
        }

    @Test fun unpair() = shoot("Settings_Unpair") { UnpairContent(UnpairUi("Deniz"), {}, {}, {}, {}) }

    @Test fun unpairEnd() =
        shoot("Settings_UnpairEnd", scrollToEnd = true) {
            UnpairContent(UnpairUi("Deniz", typed = "deniz"), {}, {}, {}, {})
        }

    private fun delete(
        name: String,
        state: DeleteUi,
    ) = shoot("Settings_Delete$name") { DeleteAccountContent(state, DeleteActions()) }

    @Test fun deleteExplain() = delete("Explain", DeleteUi(paired = true))

    @Test fun deleteProve() =
        delete(
            "Prove",
            DeleteUi(
                DeleteStep.Prove,
                email = "ada@example.test",
                hasPassword = true,
                hasGoogle = true,
                accountLoaded = true,
                password = "secret",
                error = FloveError.InvalidCredentials,
            ),
        )

    @Test fun deleteConfirm() = delete("Confirm", DeleteUi(DeleteStep.Confirm, accountLoaded = true))

    @Test fun farewell() = shoot("Settings_Farewell") { FarewellContent {} }

    @Test fun legal() = shoot("Settings_Legal") { LegalScreen {} }

    @Test fun licences() =
        shoot("Settings_Licences") {
            LicencesContent(
                Licences(
                    listOf(
                        LicenceGroup(
                            "MIT License (SLF4J)",
                            text = "licence_slf4j",
                            libraries = listOf("org.slf4j"),
                        ),
                        LicenceGroup(
                            "SIL Open Font License 1.1",
                            text = "licence_plus_jakarta_sans",
                            libraries = listOf("Plus Jakarta Sans"),
                        ),
                    ),
                ),
            ) {}
        }

    companion object {
        private const val SETTLE_MILLIS = 1_500L

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun devices() =
            listOf(
                arrayOf<Any>("modern_en", FloveDevice.Modern, FloveLocale.En),
                arrayOf<Any>("small_de", FloveDevice.Small, FloveLocale.De),
            )
    }
}
