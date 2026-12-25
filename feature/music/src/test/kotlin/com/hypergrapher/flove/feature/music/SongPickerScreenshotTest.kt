package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.hypergrapher.flove.core.model.music.CurrentSong
import com.hypergrapher.flove.core.model.music.FoundSong
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.Playback
import com.hypergrapher.flove.core.model.music.SongRules
import com.hypergrapher.flove.core.model.music.SongSearch
import com.hypergrapher.flove.core.model.music.SongSearchState
import com.hypergrapher.flove.core.model.music.SpotifyLink
import com.hypergrapher.flove.core.model.music.SpotifyVersion
import com.hypergrapher.flove.core.ui.songs.LocalSongBook
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.SongBook
import com.hypergrapher.flove.core.ui.songs.SongPlayer
import org.junit.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset

/** M21C: the picker, the search, "Is this the same song?" and our song (mockups `search…`, `our-song`). */
class SongPickerScreenshotTest : SongScreenshots() {
    private val premium =
        Playback(
            PlayWay.Here,
            installed = true,
            configured = true,
            wanted = true,
            link = SpotifyLink.Connected(canPlay = true),
        )

    private fun Tune.found(ms: Long) = FoundSong(ref, track.copy(durationMs = ms))

    private val spotify =
        listOf(
            Tune.Ferry.found(221_000),
            Tune.Tides.found(184_000),
            Tune.Bus.found(247_000),
            Tune.Sunday.found(202_000),
        )
    private val youtube = listOf(Tune.Lanterns.found(215_000), Tune.Kitchen.found(198_000))
    private val typed =
        SongPickerUi(
            PickerStep.Search,
            canSearch = true,
            canSearchYouTube = true,
            query = "slow",
            spotify = FoundPart(answer = SongSearch(SongSearchState.Ok, spotify)),
        )

    @Composable
    private fun Search(state: SongPickerUi) =
        CompositionLocalProvider(LocalSongPlayer provides SongPlayer(premium)) { FindSong(state, PickerActions()) }

    @Test fun search_modern_en() = english("Search_Spotify") { Search(typed) }

    @Test fun search_small_de() = german("Search_Spotify") { Search(typed) }

    private fun youTubeSaid(
        state: SongSearchState,
        back: Instant? = null,
    ) = typed.copy(
        spotify = FoundPart(answer = SongSearch(SongSearchState.Ok, spotify.take(2))),
        youtube = FoundPart(answer = SongSearch(state, youtube.takeIf { back == null }.orEmpty(), backAt = back)),
    )

    @Test fun both_modern_en() = english("Search_Both") { Search(youTubeSaid(SongSearchState.Ok)) }

    @Test fun usedUp_modern_en() =
        english("Search_UsedUp") {
            Search(youTubeSaid(SongSearchState.UsedUp, Instant.parse("2026-12-25T08:00:00Z")))
        }

    @Test fun usedUp_small_de() =
        german("Search_UsedUp") {
            Search(youTubeSaid(SongSearchState.UsedUp, Instant.parse("2026-12-25T08:00:00Z")))
        }

    @Test fun waiting_modern_en() =
        english(
            "Search_Waiting",
        ) { Search(typed.copy(spotify = FoundPart(loading = true))) }

    @Test fun nothing_small_de() =
        german("Search_Nothing") {
            Search(typed.copy(query = "xqzt", spotify = FoundPart(answer = SongSearch(SongSearchState.Ok))))
        }

    @Test fun offline_small_de() =
        german("Search_Offline") {
            Search(typed.copy(spotify = FoundPart(answer = SongSearch(SongSearchState.Unavailable))))
        }

    @Test fun start_modern_en() = english("Search_Start") { Search(typed.copy(query = "", spotify = FoundPart())) }

    @Composable
    private fun BoxScope.Menu() =
        Sheet {
            val current = CurrentSong(Tune.Harvest.ref, Tune.Harvest.title, Tune.Harvest.artist, playing = true)
            PickerMenu(
                SongPickerUi(canSearch = true, canSearchYouTube = true, current = current, oursCount = 7),
                PickerActions(),
            )
        }

    @Test fun menu_modern_en() = english("SongPicker_Menu") { Menu() }

    @Test fun menu_small_de() = german("SongPicker_Menu") { Menu() }

    @Test fun name_small_de() =
        german("SongPicker_Name") {
            Sheet { PasteSong(SongPickerUi(PickerStep.Link, unnamed = Tune.Ferry.ref), PickerActions()) }
        }

    @Composable
    private fun BoxScope.Same() =
        Sheet {
            val live =
                SpotifyVersion(
                    Tune.Sunday.ref.id,
                    sure = false,
                    title = "Paper Lanterns (Live)",
                    artist = "Lale and the Harbour",
                    durationMs = 229_000,
                )
            val track = Tune.Lanterns.track.copy(durationMs = 215_000, spotify = live)
            SameSong(PlayableSong(Tune.Lanterns.ref, track = track), onAnswer = {})
        }

    @Test fun same_modern_en() = english("Player_SameSong") { Same() }

    @Test fun same_small_de() = german("Player_SameSong") { Same() }

    private val sunday = SongFixtures.all.first { it.id == Tune.Sunday.name }

    @Composable
    private fun Ours(content: @Composable () -> Unit) =
        CompositionLocalProvider(
            LocalSongBook provides SongBook(mapOf(sunday.id to sunday), sunday.id),
            LocalSongPlayer provides SongPlayer(premium),
            content = content,
        )

    @Test fun ourSong_modern_en() =
        english("Song_Ours") {
            Ours { SongContent(SongUi(SongFixtures.people, sunday, now = SongFixtures.now), true, SongActions()) }
        }

    @Test fun ourSongMenu_small_de() =
        german("Song_Menu") {
            Sheet { SongMenu(mine = true, ours = false, onOurs = {}, onRename = {}, onRemove = {}) }
        }

    @Test fun ourSongOnTop_small_de() =
        german("OurSongs_OurSong") {
            Ours {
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
        }
}
