package com.hypergrapher.flove.feature.us

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.rituals.Appreciation
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class JarScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 20)

    private fun note(
        id: String,
        fromMe: Boolean,
        body: String,
        daysAgo: Long,
        hearted: Boolean = false,
    ) = Appreciation(
        id = id,
        fromUser = if (fromMe) "me" else "partner",
        toUser = if (fromMe) "partner" else "me",
        body = body,
        day = today.minusDays(daysAgo),
        heartedAt = if (hearted) Instant.parse("2026-12-19T21:00:00Z") else null,
        createdAt = Instant.parse("2026-12-19T20:00:00Z").minusSeconds(daysAgo * 86_400),
    )

    private fun jar(notes: List<Appreciation>?) =
        JarUiState(
            myId = "me",
            partnerName = "Deniz",
            notes = notes,
            notesInJar = notes?.size ?: 0,
            premium = false,
        )

    private val filled =
        listOf(
            note("n1", fromMe = false, body = "You made the tea without being asked. Thank you.", daysAgo = 0),
            note(
                "n2",
                fromMe = false,
                body = "Your laugh in the car this morning was the best part of my day.",
                daysAgo = 1,
                hearted = true,
            ),
            note("n3", fromMe = true, body = "Thanks for holding my hand in the queue at the bakery.", daysAgo = 2),
            note("n4", fromMe = false, body = "I love how you plan our walks.", daysAgo = 5),
        )

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: JarUiState,
    ) = rule.captureScreen(name, device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { JarContent(state) }
    }

    @Test fun empty_modern_en() = shoot("Jar_Empty", FloveDevice.Modern, FloveLocale.En, jar(emptyList()))

    @Test fun empty_small_de() = shoot("Jar_Empty", FloveDevice.Small, FloveLocale.De, jar(emptyList()))

    @Test fun filled_modern_en() = shoot("Jar_Filled", FloveDevice.Modern, FloveLocale.En, jar(filled))

    @Test fun filled_small_de() = shoot("Jar_Filled", FloveDevice.Small, FloveLocale.De, jar(filled))
}
