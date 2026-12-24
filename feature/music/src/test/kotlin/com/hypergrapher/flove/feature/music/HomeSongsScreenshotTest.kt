package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.music.CurrentSong
import org.junit.Test
import java.time.Duration

class HomeSongsScreenshotTest : SongScreenshots() {
    private val both =
        HomeSongsUi(
            people = SongFixtures.people,
            theirs = SongFixtures.ferry,
            mine = SongFixtures.lanterns,
            nextPick = Duration.ofHours(11),
            theirMoment =
                SongFixtures.moment(
                    Tune.Tides,
                    SongFixtures.PARTNER,
                    "2026-12-24T13:00:00Z",
                    "On repeat all morning.",
                ),
            myMoment = SongFixtures.moment(Tune.Bus, SongFixtures.ME, "2026-12-23T20:00:00Z"),
            spotify = SongFixtures.spotify(playing = true),
            now = SongFixtures.now,
        )
    private val nobody = HomeSongsUi(people = SongFixtures.people, now = SongFixtures.now)
    private val fresh =
        both.copy(
            mine = null,
            theirMoment = both.theirMoment?.copy(setAt = SongFixtures.now.minusSeconds(20)),
            added =
                Tune.Harvest.let { JustAdded(CurrentSong(it.ref, it.title, it.artist, playing = true), both.myMoment) },
        )

    @Composable
    private fun BoxScope.Cards(state: HomeSongsUi) =
        HomeSongsContent(
            state,
            HomeSongsActions(),
            Modifier.verticalScroll(rememberScrollState()).padding(FloveTheme.spacing.screen),
            animate = false,
        )

    @Test fun both_modern_en() = english("HomeSongs_Both") { Cards(both) }

    @Test fun both_small_de() = german("HomeSongs_Both") { Cards(both) }

    @Test fun nobody_modern_en() = english("HomeSongs_Nobody") { Cards(nobody) }

    @Test fun nobody_small_de() = german("HomeSongs_Nobody") { Cards(nobody) }

    @Test fun fresh_modern_en() = english("HomeSongs_Fresh") { Cards(fresh) }

    @Test fun fresh_small_de() = german("HomeSongs_Fresh") { Cards(fresh) }

    private val quiet = both.copy(spotify = SongFixtures.spotify(playing = false))

    @Test fun quiet_modern_en() = english("Moment_Quiet") { Sheet { SpotifyQuiet(quiet, SpotifyHintActions()) } }

    @Test fun quiet_small_de() = german("Moment_Quiet") { Sheet { SpotifyQuiet(quiet, SpotifyHintActions()) } }

    @Test fun setup_modern_en() = english("Moment_Setup") { Sheet { SpotifySetup(SpotifyHintActions()) } }

    @Test fun setup_small_de() = german("Moment_Setup") { Sheet { SpotifySetup(SpotifyHintActions()) } }

    @Composable
    private fun Mine() = MyMoment(both, both.myMoment!!, {}, {}, {})

    @Test fun mine_modern_en() = english("Moment_Mine") { Sheet { Mine() } }

    @Test fun mine_small_de() = german("Moment_Mine") { Sheet { Mine() } }
}
