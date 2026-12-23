package com.hypergrapher.flove.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.github.takahirom.roborazzi.captureRoboImage
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.HandCard
import com.hypergrapher.flove.core.model.QuestionKind
import com.hypergrapher.flove.core.model.TodayCardState
import com.hypergrapher.flove.core.model.memories.OnThisDayMemory
import com.hypergrapher.flove.core.model.rituals.Feeling
import com.hypergrapher.flove.core.model.rituals.FeelingsState
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.Assert.assertEquals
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
class HomeScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun home(
        state: TodayCardState,
        mine: Int,
        partner: Int,
    ) = HomeUiState(
        myName = "Ada",
        partnerName = "Deniz",
        togetherSince = LocalDate.of(2025, 10, 30),
        daysTogether = 412,
        today =
            TodayCardUi(
                state,
                mine,
                partner,
                4,
                QuestionKind.entries.mapIndexed { i, kind -> HandCard(kind, i < mine, i < partner) },
            ),
    )

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: HomeUiState,
    ) = rule.captureScreen(name, device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { HomeContent(state, animate = false) }
    }

    @Test fun start_modern_en() =
        shoot("Home_TodayStart", FloveDevice.Modern, FloveLocale.En, home(TodayCardState.Start, 0, 0))

    @Test fun start_small_de() =
        shoot(
            "Home_TodayStart",
            FloveDevice.Small,
            FloveLocale.De,
            home(TodayCardState.Start, 0, 1),
        )

    @Test fun continue_modern_en() =
        shoot("Home_TodayContinue", FloveDevice.Modern, FloveLocale.En, home(TodayCardState.Continue(2, 4), 2, 1))

    @Test fun continue_small_de() =
        shoot("Home_TodayContinue", FloveDevice.Small, FloveLocale.De, home(TodayCardState.Continue(2, 4), 2, 4))

    // review M19 L6: with large text the hand lies above the words
    @Test fun continue_small_de_largeText() =
        rule.captureScreen("Home_TodayContinue", FloveDevice.Small, FloveLocale.De, fontScale = LARGE_TEXT) {
            Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg).padding(FloveTheme.spacing.screen)) {
                TodayCard(home(TodayCardState.Continue(2, 4), 2, 4), onOpen = {})
            }
        }

    @Test fun seeAnswers_modern_en() =
        shoot("Home_TodaySeeAnswers", FloveDevice.Modern, FloveLocale.En, home(TodayCardState.SeeAnswers, 4, 4))

    @Test fun seeAnswers_small_de() =
        shoot("Home_TodaySeeAnswers", FloveDevice.Small, FloveLocale.De, home(TodayCardState.SeeAnswers, 4, 4))

    @Test fun waiting_modern_en() =
        shoot("Home_TodayWaiting", FloveDevice.Modern, FloveLocale.En, home(TodayCardState.WaitingForPartner, 4, 2))

    @Test fun waiting_small_de() =
        shoot("Home_TodayWaiting", FloveDevice.Small, FloveLocale.De, home(TodayCardState.WaitingForPartner, 4, 2))

    private val onThisDay =
        OnThisDayMemory(
            id = "m5",
            title = "Our first snow walk",
            happenedOn = LocalDate.of(2025, 12, 16),
            placeName = "Belgrad Forest",
            coverPath = null,
            yearsAgo = 1,
        )

    @Test fun onThisDay_modern_en() =
        shoot(
            "Home_OnThisDay",
            FloveDevice.Modern,
            FloveLocale.En,
            home(TodayCardState.Start, 0, 0).copy(onThisDay = onThisDay),
        )

    @Test fun onThisDay_small_de() =
        shoot(
            "Home_OnThisDay",
            FloveDevice.Small,
            FloveLocale.De,
            home(TodayCardState.Start, 0, 0).copy(onThisDay = onThisDay),
        )

    /** The hero with everything on: the partner here, both moods, the streak, the evening. */
    private val full =
        home(TodayCardState.SeeAnswers, 4, 4).copy(
            partnerHere = true,
            hour = 20,
            streakCurrent = 18,
            feelings =
                FeelingsState(
                    mine = Feeling("happy", Instant.parse("2026-12-16T18:00:00Z"), Instant.MAX),
                    partner = Feeling("tired", Instant.parse("2026-12-16T18:00:00Z"), Instant.MAX),
                ),
            nudgesToday = 3,
        )

    private fun shootHero(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: HomeUiState = full,
        fontScale: Float = 1f,
    ) = rule.captureScreen(name, device, locale, fontScale = fontScale, systemBars = true, settleMillis = SETTLE) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
            HomeContent(state, animate = false, showNotificationPrompt = device == FloveDevice.TallSmall)
        }
    }

    @Test fun hero_modern_en() = shootHero("Home_Hero", FloveDevice.Modern, FloveLocale.En)

    @Test fun hero_small_de() = shootHero("Home_Hero", FloveDevice.Small, FloveLocale.De)

    @Test fun page_modern_en() = shootHero("Home_Page", FloveDevice.TallModern, FloveLocale.En)

    @Test fun page_small_de() = shootHero("Home_Page", FloveDevice.TallSmall, FloveLocale.De)

    @Test fun heroLargeText_small_de() =
        shootHero("Home_HeroLargeText", FloveDevice.Small, FloveLocale.De, fontScale = LARGE_TEXT)

    // review design polish L9
    @Test fun heroSomewhatLargeText_small_de() =
        shootHero("Home_HeroLargeText", FloveDevice.Small, FloveLocale.De, fontScale = SOMEWHAT_LARGE_TEXT)

    /**
     * Review design polish L9: with a status bar drawn over the window, at the top of the page and scrolled, where
     * the shade has to keep the clock readable.
     */
    @Test fun heroStatusBar_small_de() {
        rule.captureScreen(
            "Home_HeroStatusBar",
            FloveDevice.Small,
            FloveLocale.De,
            systemBars = true,
            settleMillis = SETTLE,
        ) {
            Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
                HomeContent(full, animate = false)
                FakeStatusBar()
            }
        }
        rule.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, SCROLLED) }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("screenshots/Home_HeroStatusBarScrolled_small_de.png")
    }

    /** The clock and the battery, as the system draws them over an edge-to-edge window. */
    @Composable
    private fun FakeStatusBar() =
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .padding(horizontal = FloveTheme.spacing.s4),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("09:41", style = FloveTheme.type.caption, color = FloveTheme.colors.text)
            Text("100 %", style = FloveTheme.type.caption, color = FloveTheme.colors.text)
        }

    // review design polish L4
    @Test fun theStreakNumberOpensUsWithoutAStartDate() {
        var opened = 0
        rule.setContent {
            FloveTheme {
                HomeContent(
                    home(TodayCardState.Start, 0, 0).copy(togetherSince = null, daysTogether = null, streakCurrent = 5),
                    onOpenUs = { opened++ },
                    animate = false,
                )
            }
        }
        rule.onNodeWithContentDescription("5", substring = true).assertHasClickAction().performClick()
        assertEquals(1, opened)
    }

    /** Without a start date the names are the title; the night greets differently. */
    @Test fun heroNoDate_small_de() =
        shootHero(
            "Home_HeroNoDate",
            FloveDevice.Small,
            FloveLocale.De,
            home(TodayCardState.WaitingForPartner, 4, 2)
                .copy(togetherSince = null, daysTogether = null, hour = 1, streakCurrent = 0),
        )

    private companion object {
        const val SETTLE = 3_000L
        const val LARGE_TEXT = 1.6f
        const val SOMEWHAT_LARGE_TEXT = 1.3f
        const val SCROLLED = 300f
    }
}
