package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hypergrapher.flove.core.model.music.SongPlace
import com.hypergrapher.flove.core.model.music.Track
import org.junit.Test

class ShareSongScreenshotTest : SongScreenshots() {
    private val found =
        ShareSongUi(
            step = ShareStep.Song,
            people = SongFixtures.people,
            ref = Tune.Lanterns.ref,
            track = Tune.Lanterns.track,
            note = "our balcony in June",
        )
    private val typed =
        ShareSongUi(
            step = ShareStep.Song,
            people = SongFixtures.people,
            ref = Tune.Harvest.ref,
            title = "Slow Ferry",
            place = SongPlace.Moment,
            pickedToday = true,
            error = ShareError.Offline,
        )

    @Composable
    private fun BoxScope.Share(state: ShareSongUi) {
        ShareBackdrop(state)
        Sheet { ShareSongContent(state, ShareSongActions(), Modifier.verticalScroll(rememberScrollState())) }
    }

    @Test fun found_modern_en() = english("Share_Found") { Share(found) }

    @Test fun found_small_de() = german("Share_Found") { Share(found) }

    /** Spotify without a key names no artist. */
    @Test fun noArtist_modern_en() = english("Share_NoArtist") { Share(found.copy(track = Track("Paper Lanterns"))) }

    @Test fun typed_modern_en() = english("Share_Typed") { Share(typed) }

    @Test fun typed_small_de() = german("Share_Typed") { Share(typed) }

    @Test fun pick_modern_en() = english("Share_Pick") { Share(ShareSongUi(people = SongFixtures.people)) }

    @Test fun pick_small_de() = german("Share_Pick") { Share(ShareSongUi(people = SongFixtures.people)) }

    @Test fun bad_modern_en() = english("Share_Bad") { Share(ShareSongUi(ShareStep.Bad, SongFixtures.people)) }

    @Test fun bad_small_de() = german("Share_Bad") { Share(ShareSongUi(ShareStep.Bad, SongFixtures.people)) }
}
