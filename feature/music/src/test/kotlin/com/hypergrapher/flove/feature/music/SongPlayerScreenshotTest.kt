package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.Playback
import com.hypergrapher.flove.core.model.music.SongRules
import com.hypergrapher.flove.core.model.music.SpotifyLink
import com.hypergrapher.flove.core.model.music.SpotifyPlayer
import com.hypergrapher.flove.core.model.music.SpotifyProblem
import com.hypergrapher.flove.core.model.music.playable
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.SongPlayer
import org.junit.Test
import java.time.YearMonth
import java.time.ZoneOffset

/** M21B: Spotify as the player (mockups `connect…`, `play…`, `play-all`). */
class SongPlayerScreenshotTest : SongScreenshots() {
    private val off = Playback(PlayWay.Connect, installed = true, configured = true)
    private val premium = off.copy(way = PlayWay.Here, wanted = true, link = SpotifyLink.Connected(canPlay = true))
    private val free = off.copy(way = PlayWay.InSpotify, wanted = true, link = SpotifyLink.Connected(canPlay = false))
    private val missing = Playback(configured = true)

    private fun Playback.playing(
        song: PlayableSong,
        next: PlayableSong? = null,
    ) = copy(
        player = SpotifyPlayer(song.ref, song.title.orEmpty(), song.artist, 221_000, 84_000, SongFixtures.now, true),
        song = song,
        next = next,
    )

    @Composable
    private fun BoxScope.With(
        playback: Playback,
        content: @Composable BoxScope.() -> Unit,
    ) = CompositionLocalProvider(
        LocalSongPlayer provides SongPlayer(playback, now = { SongFixtures.now }),
    ) { content() }

    @Composable
    private fun Settings(playback: Playback) = MusicSettingsContent(SongPlayer(playback), {}, {}, animate = false)

    @Test fun settingsOff_modern_en() = english("MusicSettings_Off") { Settings(off) }

    @Test fun settingsOff_small_de() = german("MusicSettings_Off") { Settings(off) }

    @Test fun settingsPremium_modern_en() = english("MusicSettings_Premium") { Settings(premium) }

    @Test fun settingsPremium_small_de() = german("MusicSettings_Premium") { Settings(premium) }

    @Test fun settingsFree_modern_en() = english("MusicSettings_Free") { Settings(free) }

    @Test fun settingsFree_small_de() = german("MusicSettings_Free") { Settings(free) }

    @Test fun settingsMissing_modern_en() = english("MusicSettings_Missing") { Settings(missing) }

    @Test fun settingsMissing_small_de() = german("MusicSettings_Missing") { Settings(missing) }

    @Composable
    private fun BoxScope.Connect(problem: SpotifyProblem? = null) =
        Sheet { ConnectSpotify(connecting = false, problem, {}, onInstead = {}, onOpen = null) }

    @Test fun connect_modern_en() = english("Player_Connect") { Connect() }

    @Test fun connect_small_de() = german("Player_Connect") { Connect(SpotifyProblem.SignedOut) }

    @Composable
    private fun Page() =
        SongContent(SongUi(SongFixtures.people, SongFixtures.ferry, now = SongFixtures.now), true, SongActions())

    private val ferry = SongFixtures.ferry.playable()

    @Test fun playing_modern_en() = english("Song_Playing") { With(premium.playing(ferry)) { Page() } }

    @Test fun playing_small_de() = german("Song_Playing") { With(premium.playing(ferry)) { Page() } }

    @Test fun free_modern_en() = english("Song_Free") { With(free) { Page() } }

    @Test fun free_small_de() = german("Song_Free") { With(free) { Page() } }

    @Composable
    private fun BoxScope.PlayAll() =
        With(premium.playing(ferry, SongFixtures.all[3].playable())) {
            OurSongsContent(
                OurSongsUi(
                    loaded = true,
                    people = SongFixtures.people,
                    count = SongFixtures.all.size,
                    since = YearMonth.of(2026, 11),
                    months = SongRules.byMonth(SongFixtures.all, ZoneOffset.UTC),
                    now = SongFixtures.now,
                ),
                OurSongsActions(),
            )
        }

    @Test fun playAll_modern_en() = english("OurSongs_PlayAll") { PlayAll() }

    @Test fun playAll_small_de() = german("OurSongs_PlayAll") { PlayAll() }
}
