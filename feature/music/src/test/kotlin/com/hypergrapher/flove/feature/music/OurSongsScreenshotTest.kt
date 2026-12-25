package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.data.HumPlayback
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.loadSongTone
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongRules
import com.hypergrapher.flove.core.model.music.Track
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.Test
import java.time.YearMonth
import java.time.ZoneOffset

class OurSongsScreenshotTest : SongScreenshots() {
    @get:Rule val covers = PaintedCovers()

    private val list =
        OurSongsUi(
            loaded = true,
            people = SongFixtures.people,
            count = SongFixtures.all.size,
            since = YearMonth.of(2026, 11),
            months = SongRules.byMonth(SongFixtures.all, ZoneOffset.UTC),
            now = SongFixtures.now,
        )
    private val covered = list.copy(asCovers = true)
    private val withHum = listOf(SongFixtures.lanterns, SongFixtures.hum, SongFixtures.ferry)
    private val hums =
        list.copy(
            hasHums = true,
            count = withHum.size,
            months = SongRules.byMonth(withHum, ZoneOffset.UTC),
            humming = HumPlayback(SongFixtures.hum.id, progress = 0.4f),
        )
    private val empty = OurSongsUi(loaded = true, people = SongFixtures.people, now = SongFixtures.now)

    @Test fun list_modern_en() = english("OurSongs_List") { OurSongsContent(list, OurSongsActions()) }

    @Test fun list_small_de() = german("OurSongs_List") { OurSongsContent(list, OurSongsActions()) }

    @Test fun covers_modern_en() = english("OurSongs_Covers") { OurSongsContent(covered, OurSongsActions()) }

    @Test fun covers_small_de() = german("OurSongs_Covers") { OurSongsContent(covered, OurSongsActions()) }

    @Test fun empty_modern_en() = english("OurSongs_Empty") { OurSongsContent(empty, OurSongsActions()) }

    @Test fun empty_small_de() = german("OurSongs_Empty") { OurSongsContent(empty, OurSongsActions()) }

    @Test fun hums_modern_en() = english("OurSongs_Hums") { OurSongsContent(hums, OurSongsActions()) }

    @Test fun hums_small_de() =
        german(
            "OurSongs_Hums",
        ) { OurSongsContent(hums.copy(asCovers = true), OurSongsActions()) }

    @Test fun hum_modern_en() = english("Song_Hum") { Page(SongFixtures.hum) }

    @Test fun humGone_small_de() = german("Song_HumGone") { Page(SongFixtures.hum.copy(hum = null)) }

    @Composable
    private fun BoxScope.Card() = OurSongsCardContent(list, {}, Modifier.padding(FloveTheme.spacing.screen))

    @Test fun card_modern_en() = english("OurSongs_Card") { Card() }

    @Test fun card_small_de() = german("OurSongs_Card") { Card() }

    @Composable
    private fun Page(
        song: Song,
        installed: Boolean = true,
    ) = SongContent(SongUi(SongFixtures.people, song, now = SongFixtures.now), installed, SongActions())

    @Test fun song_modern_en() = english("Song_Theirs") { Page(SongFixtures.ferry) }

    @Test fun song_small_de() = german("Song_Theirs") { Page(SongFixtures.ferry) }

    /** Mine, still without a name, and no music app on the phone. */
    @Test fun unnamed_modern_en() = english("Song_Unnamed") { Page(SongFixtures.all[5], installed = false) }

    /** A video's cover comes with black bars: they are cut away, and the page glows in its colour. */
    @Test fun cover_modern_en() {
        val cover = "https://covers.test/a.jpg"
        // worked out off the main thread in the app; the picture must not depend on when that ends
        runBlocking { withTimeout(COVER_MS) { loadSongTone(ApplicationProvider.getApplicationContext(), cover) } }
        english("Song_Cover") {
            Page(SongFixtures.lanterns.copy(track = Track("Paper Lanterns", "Lale and the Harbour", cover, 480, 360)))
        }
    }

    private companion object {
        const val COVER_MS = 10_000L
    }
}
