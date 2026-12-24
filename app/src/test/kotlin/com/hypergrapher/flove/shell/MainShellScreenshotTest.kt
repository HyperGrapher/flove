package com.hypergrapher.flove.shell

import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.GameFixtures
import com.hypergrapher.flove.core.testing.captureScreen
import com.hypergrapher.flove.feature.explore.ExploreActions
import com.hypergrapher.flove.feature.explore.ExploreContent
import com.hypergrapher.flove.feature.explore.ExploreRoutes
import com.hypergrapher.flove.feature.explore.ExploreUiState
import com.hypergrapher.flove.feature.feed.FeedContent
import com.hypergrapher.flove.feature.feed.FeedUiState
import com.hypergrapher.flove.feature.home.HomeContent
import com.hypergrapher.flove.feature.home.HomeUiState
import com.hypergrapher.flove.feature.memories.MemoriesContent
import com.hypergrapher.flove.feature.memories.MemoriesUiState
import com.hypergrapher.flove.feature.us.UsContent
import com.hypergrapher.flove.feature.us.UsUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MainShellScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val tabs: List<Pair<String, @androidx.compose.runtime.Composable () -> Unit>> =
        listOf(
            "home" to { HomeContent(homeSample, animate = false) },
            "explore" to { ExploreContent(exploreSample, ExploreRoutes(), ExploreActions()) },
            "feed" to { FeedContent(FeedUiState(loaded = true, today = java.time.LocalDate.of(2026, 12, 17))) },
            "memories" to {
                MemoriesContent(
                    state = MemoriesUiState(memories = emptyList()),
                    onView = {},
                    onOpenMemory = {},
                    onAddMemory = {},
                    onOpenPremium = {},
                )
            },
            "us" to { UsContent(UsUiState(myId = "me", myName = "Ada", partnerName = "Deniz", daysTogether = 412)) },
        )

    private val exploreSample =
        ExploreUiState(GameFixtures.newCouple, people = GameFixtures.people, now = GameFixtures.now)

    private val homeSample =
        HomeUiState(
            myName = "Ada",
            partnerName = "Deniz",
            togetherSince = java.time.LocalDate.of(2025, 10, 30),
            daysTogether = 412,
        )

    private fun capture(
        index: Int,
        device: FloveDevice,
        locale: FloveLocale,
    ) {
        val (name, screen) = tabs[index]
        composeRule.captureScreen("MainShell_$name", device, locale) {
            MainShell(selectedIndex = index, onTabSelected = {}, feedBadgeCount = 0) { screen() }
        }
    }

    @Test fun home_modern_en() = capture(0, FloveDevice.Modern, FloveLocale.En)

    @Test fun explore_modern_en() = capture(1, FloveDevice.Modern, FloveLocale.En)

    @Test fun feed_modern_en() = capture(2, FloveDevice.Modern, FloveLocale.En)

    @Test fun memories_modern_en() = capture(3, FloveDevice.Modern, FloveLocale.En)

    @Test fun us_modern_en() = capture(4, FloveDevice.Modern, FloveLocale.En)

    @Test fun home_small_de() = capture(0, FloveDevice.Small, FloveLocale.De)

    @Test fun explore_small_de() = capture(1, FloveDevice.Small, FloveLocale.De)

    @Test fun feed_small_de() = capture(2, FloveDevice.Small, FloveLocale.De)

    @Test fun memories_small_de() = capture(3, FloveDevice.Small, FloveLocale.De)

    @Test fun us_small_de() = capture(4, FloveDevice.Small, FloveLocale.De)
}
