package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.hypergrapher.flove.core.common.flatMap
import com.hypergrapher.flove.core.data.AccountWork
import com.hypergrapher.flove.core.data.SpotifySignal
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.music.AccountProblem
import com.hypergrapher.flove.core.model.music.CommonSong
import com.hypergrapher.flove.core.model.music.CommonSongs
import com.hypergrapher.flove.core.model.music.CommonSpan
import com.hypergrapher.flove.core.model.music.FoundSong
import com.hypergrapher.flove.core.model.music.Listening
import com.hypergrapher.flove.core.model.music.MusicAccount
import com.hypergrapher.flove.core.model.music.OurPlaylist
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.Playback
import com.hypergrapher.flove.core.model.music.RecentSong
import com.hypergrapher.flove.core.model.music.SongRules
import com.hypergrapher.flove.core.model.music.SpotifyPart
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.SongPlayer
import com.hypergrapher.flove.core.ui.songs.songArt
import org.junit.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset

/** The Spotify account of M21F: its page, the live line on Home, the last plays and what we both play. */
class YourSpotifyScreenshotTest : SongScreenshots() {
    private val all = SpotifyPart.entries.flatMap { it.scopes }.toSet()
    private val on =
        YourSpotifyUi(
            MusicAccount(
                connected = true,
                works = true,
                scopes = all,
                showNow = true,
                showRecent = true,
                shareTaste = true,
                playlist = OurPlaylist("playlist0001", songs = 21, leftOut = 2),
            ),
            partner = "Deniz",
            covers = listOf(Tune.Ferry, Tune.Sunday, Tune.Bus, Tune.Orange).map { songArt(it.ref, null) },
        )
    private val off = YourSpotifyUi(MusicAccount(), partner = "Deniz")
    private val again =
        on.copy(
            account = on.account?.copy(works = false, again = true),
            work = AccountWork(problem = AccountProblem.Again),
        )

    @Composable
    private fun Page(state: YourSpotifyUi) = YourSpotifyContent(state, YourSpotifyActions(), animate = false)

    @Test fun on_modern_en() = english("Account_On") { Page(on) }

    @Test fun on_small_de() = german("Account_On") { Page(on) }

    @Test fun off_modern_en() = english("Account_Off") { Page(off) }

    @Test fun off_small_de() = german("Account_Off") { Page(off) }

    @Test fun again_modern_en() = english("Account_Again") { Page(again) }

    @Test fun again_small_de() = german("Account_Again") { Page(again) }

    private fun found(
        tune: Tune,
        seconds: Long = 238,
    ) = FoundSong(tune.ref, tune.track.copy(durationMs = seconds * 1_000))

    private fun listening(tune: Tune) =
        Listening(found(tune), playing = true, positionMs = 102_000, at = SongFixtures.now)

    private val live =
        HomeSongsUi(
            people = SongFixtures.people,
            theirMoment =
                SongFixtures.moment(Tune.Tides, SongFixtures.PARTNER, "2026-12-24T13:00:00Z", "On repeat all morning."),
            myMoment = SongFixtures.moment(Tune.Bus, SongFixtures.ME, "2026-12-23T20:00:00Z"),
            spotify = SongFixtures.spotify(playing = true),
            listening = listening(Tune.Kitchen),
            iShow = true,
            now = SongFixtures.now,
        )

    @Composable
    private fun Card(state: HomeSongsUi) =
        MomentCard(
            state,
            HomeSongsActions(),
            Modifier.verticalScroll(rememberScrollState()).padding(FloveTheme.spacing.screen),
            animate = false,
        )

    @Test fun live_modern_en() = english("Moment_Live") { Card(live) }

    @Test fun live_small_de() = german("Moment_Live") { Card(live) }

    @Test fun same_modern_en() = english("Moment_LiveSame") { Card(live.copy(listening = listening(Tune.Tides))) }

    /** No Spotify on this phone, but the account hears the computer. */
    @Test fun same_small_de() {
        val there = SongFixtures.spotify(playing = true).song
        val signal = SpotifySignal(heard = true, elsewhere = there)
        german("Moment_LiveSame") { Card(live.copy(listening = listening(Tune.Tides), spotify = signal)) }
    }

    private fun played(
        tune: Tune,
        vararg at: String,
    ) = RecentSong(found(tune), at.map { Instant.parse(it) })

    private val recent =
        SongPickerUi(
            step = PickerStep.Search,
            canSearch = true,
            now = SongFixtures.now,
            oursCount = 23,
            recent =
                listOf(
                    played(
                        Tune.Ferry,
                        "2026-12-24T09:00:00Z",
                        "2026-12-23T09:00:00Z",
                        "2026-12-22T09:00:00Z",
                        "2026-12-21T09:00:00Z",
                    ),
                    played(Tune.Tides, "2026-12-24T12:00:00Z", "2026-12-24T08:00:00Z"),
                    played(Tune.Bus, "2026-12-23T12:00:00Z"),
                    played(Tune.Harvest, "2026-12-21T12:00:00Z"),
                    played(Tune.Sunday, "2026-12-10T12:00:00Z"),
                ),
        )

    @Test fun recent_modern_en() = english("Picker_Recent") { FindSong(recent, PickerActions()) }

    @Test fun recent_small_de() = german("Picker_Recent") { PickFromRecent(recent, PickerActions()) }

    @Test fun recentMenu_modern_en() = english("Picker_RecentMenu") { Sheet { PickerMenu(recent, PickerActions()) } }

    private val common =
        CommonSongs(
            both =
                listOf(
                    CommonSong(found(Tune.Sunday), CommonSpan.Year),
                    CommonSong(found(Tune.Tides), CommonSpan.Month),
                    CommonSong(found(Tune.Harvest), CommonSpan.Apart),
                ),
            tips = listOf(found(Tune.Ferry)),
        )

    @Composable
    private fun Both(songs: CommonSongs) {
        val player = SongPlayer(Playback(way = PlayWay.Here, installed = true, configured = true, wanted = true))
        CompositionLocalProvider(LocalSongPlayer provides player) {
            CommonSongsContent(CommonSongsUi(SongFixtures.people, songs, asked = true), {})
        }
    }

    @Test fun both_modern_en() = english("Common_Songs") { Both(common) }

    @Test fun both_small_de() = german("Common_Songs") { Both(common) }

    @Test fun none_small_de() = german("Common_None") { Both(CommonSongs()) }

    @Test fun onTop_modern_en() =
        english("OurSongs_Common") {
            OurSongsContent(
                OurSongsUi(
                    loaded = true,
                    people = SongFixtures.people,
                    count = SongFixtures.all.size,
                    since = YearMonth.of(2026, 11),
                    months = SongRules.byMonth(SongFixtures.all, ZoneOffset.UTC),
                    now = SongFixtures.now,
                    common = common,
                    playlist = on.account?.playlist,
                ),
                OurSongsActions(),
            )
        }
}
