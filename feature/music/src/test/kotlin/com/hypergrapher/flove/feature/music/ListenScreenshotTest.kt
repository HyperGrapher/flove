package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hypergrapher.flove.core.data.StepState
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.music.ListenSession
import com.hypergrapher.flove.core.model.music.ListenState
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.testing.listenSong
import org.junit.Test
import java.time.Instant

/** "Listen together" (M21G): every state of the page, Up next, the banner and the song's own page. */
class ListenScreenshotTest : SongScreenshots() {
    private val now = Instant.parse("2026-12-24T22:14:00Z")
    private val both = setOf(SongFixtures.ME, SongFixtures.PARTNER)

    private fun row(
        tune: Tune,
        by: String,
        seconds: Long = 221,
    ) = listenSong(PlayableSong(tune.ref, track = tune.track.copy(durationMs = seconds * 1_000)), by)

    private val on =
        ListenSession(
            id = "one",
            state = ListenState.On,
            startedBy = SongFixtures.PARTNER,
            createdAt = now.minusSeconds(600),
            song = row(Tune.Ferry, SongFixtures.PARTNER),
            queue =
                listOf(
                    row(Tune.Lanterns, SongFixtures.ME),
                    row(Tune.Sunday, SongFixtures.PARTNER),
                    row(Tune.Bus, SongFixtures.ME),
                ),
            positionMs = 102_000,
            playing = true,
            changedAt = now,
            here = both,
            canPlay = both,
            played = 9,
            beganAt = now.minusSeconds(34 * 60),
        )
    private val asked =
        on.copy(state = ListenState.Invited, playing = false, beganAt = null, queue = emptyList(), createdAt = now)

    private fun ui(
        session: ListenSession?,
        step: StepState = StepState(),
    ) = ListenUi(SongFixtures.people, session, step, now = now)

    @Composable
    private fun Page(
        ui: ListenUi,
        way: PlayWay = PlayWay.Here,
    ) = ListenContent(ui, way, ListenActions(), animate = false)

    @Test fun invited_modern_en() = english("Listen_Invited") { Page(ui(asked)) }

    @Test fun invited_small_de() = german("Listen_Invited") { Page(ui(asked)) }

    @Test fun asked_modern_en() = english("Listen_Asked") { Page(ui(asked.copy(startedBy = SongFixtures.ME))) }

    @Test fun asked_small_de() =
        german("Listen_Asked") { Page(ui(asked.copy(startedBy = SongFixtures.ME)), PlayWay.InSpotify) }

    @Test fun waiting_modern_en() = english("Listen_Waiting") { Page(ui(asked.copy(state = ListenState.Waiting))) }

    @Test fun together_modern_en() = english("Listen_Together") { Page(ui(on)) }

    @Test fun together_small_de() = german("Listen_Together") { Page(ui(on)) }

    @Test fun byHand_modern_en() = english("Listen_ByHand") { Page(ui(on), PlayWay.InSpotify) }

    @Test fun byHand_small_de() = german("Listen_ByHand") { Page(ui(on), PlayWay.InSpotify) }

    @Test fun held_small_de() =
        german("Listen_Held") {
            Page(ui(on.copy(queue = emptyList(), canPlay = setOf(SongFixtures.ME)), StepState(held = true)))
        }

    private val over = on.copy(state = ListenState.Over, playing = false, endedAt = now, endedBy = SongFixtures.PARTNER)

    @Test fun left_modern_en() = english("Listen_Left") { Page(ui(over)) }

    @Test fun left_small_de() =
        german("Listen_Left") { Page(ui(over.copy(endedBy = SongFixtures.ME)).copy(kept = 3, heartSent = true)) }

    @Test fun queue_modern_en() =
        english("Listen_Queue") { ListenQueueContent(ui(on), ListenQueueActions(), animate = false) }

    @Test fun queue_small_de() =
        german(
            "Listen_Queue",
        ) { ListenQueueContent(ui(on), ListenQueueActions(), animate = false) }

    @Composable
    private fun Banner() =
        InvitationCard(
            SongFixtures.people,
            asked,
            InvitationActions(),
            busy = false,
            Modifier.padding(FloveTheme.spacing.s3),
            animate = false,
        )

    @Test fun banner_modern_en() = english("Listen_Banner") { Banner() }

    @Test fun banner_small_de() = german("Listen_Banner") { Banner() }
}
