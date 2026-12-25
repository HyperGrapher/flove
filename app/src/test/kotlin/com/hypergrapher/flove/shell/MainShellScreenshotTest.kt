package com.hypergrapher.flove.shell

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.model.music.ListenSession
import com.hypergrapher.flove.core.model.music.ListenState
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.Playback
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyLink
import com.hypergrapher.flove.core.model.music.SpotifyPlayer
import com.hypergrapher.flove.core.model.music.Track
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.GameFixtures
import com.hypergrapher.flove.core.testing.captureScreen
import com.hypergrapher.flove.core.testing.listenSong
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.SongMiniPlayer
import com.hypergrapher.flove.core.ui.songs.SongPlayer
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
import com.hypergrapher.flove.feature.music.ListenAsk
import com.hypergrapher.flove.feature.music.ListenMiniBar
import com.hypergrapher.flove.feature.music.ListenUi
import com.hypergrapher.flove.feature.music.LocalListen
import com.hypergrapher.flove.feature.music.SongPeople
import com.hypergrapher.flove.feature.us.UsContent
import com.hypergrapher.flove.feature.us.UsUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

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

    @Test fun us_modern_en() = capture(4, FloveDevice.Modern, FloveLocale.En)

    @Test fun feed_small_de() = capture(2, FloveDevice.Small, FloveLocale.De)

    /** The song Flove started, over Home (M21B). */
    private fun miniPlayer(
        device: FloveDevice,
        locale: FloveLocale,
    ) {
        val song = PlayableSong(SongRef(SongService.Spotify, "A".repeat(22)), track = Track("Slow Ferry", "Mira Sol"))
        val at = Instant.parse("2026-12-24T15:10:00Z")
        val playback =
            Playback(
                PlayWay.Here,
                link = SpotifyLink.Connected(canPlay = true),
                player = SpotifyPlayer(song.ref, "Slow Ferry", "Mira Sol", 221_000, 84_000, at, playing = true),
                song = song,
            )
        composeRule.captureScreen("MainShell_MiniPlayer", device, locale) {
            CompositionLocalProvider(LocalSongPlayer provides SongPlayer(playback, now = { at })) {
                MainShell(0, {}, 0, miniPlayer = { SongMiniPlayer({}) }) { tabs[0].second() }
            }
        }
    }

    @Test fun miniPlayer_modern_en() = miniPlayer(FloveDevice.Modern, FloveLocale.En)

    @Test fun miniPlayer_small_de() = miniPlayer(FloveDevice.Small, FloveLocale.De)

    /** "Listening with Deniz", while the page is closed (M21G). */
    private fun listening(
        device: FloveDevice,
        locale: FloveLocale,
    ) {
        val at = Instant.parse("2026-12-24T15:10:00Z")
        val track = Track("Slow Ferry", "Mira Sol", durationMs = 221_000)
        val song = PlayableSong(SongRef(SongService.Spotify, "A".repeat(22)), track = track)
        val session =
            ListenSession(
                "one",
                ListenState.On,
                "me",
                at,
                listenSong(song, "me"),
                positionMs = 84_000,
                playing = true,
                changedAt = at,
            )
        val ui = ListenUi(SongPeople("me", "Ada", "Deniz"), session, now = at)
        composeRule.captureScreen("MainShell_Listening", device, locale) {
            CompositionLocalProvider(LocalListen provides ListenAsk(ui, serverNow = { at })) {
                MainShell(0, {}, 0, miniPlayer = { ListenMiniBar({}, animate = false) }) { tabs[0].second() }
            }
        }
    }

    @Test fun listening_modern_en() = listening(FloveDevice.Modern, FloveLocale.En)

    @Test fun listening_small_de() = listening(FloveDevice.Small, FloveLocale.De)
}
