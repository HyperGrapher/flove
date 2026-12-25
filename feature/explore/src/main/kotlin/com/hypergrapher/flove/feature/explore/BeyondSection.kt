package com.hypergrapher.flove.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.games.AnsweredFaces
import com.hypergrapher.flove.core.designsystem.games.BeyondLook
import com.hypergrapher.flove.core.designsystem.games.BeyondTile
import com.hypergrapher.flove.core.designsystem.games.BeyondWideTile
import com.hypergrapher.flove.core.designsystem.games.CheckInCard
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.games.CheckIn
import com.hypergrapher.flove.core.model.games.CheckInRules
import com.hypergrapher.flove.core.model.games.CheckInStage
import com.hypergrapher.flove.core.model.games.ExploreRules
import com.hypergrapher.flove.core.model.games.ExtrasState
import com.hypergrapher.flove.core.model.games.YourMove
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.games.weekdayText
import java.time.Instant

/** Where the check-in stands that Explore talks about; null while the extras were never fetched. */
internal val ExploreUiState.checkInStage: CheckInStage?
    get() = extras?.let { CheckInRules.stage(CheckInRules.current(it), checkInDraft) }

/** It needs me and no round does: its card is my move, on top of Explore instead of in its section. */
internal val ExploreUiState.checkInFirst: Boolean
    get() =
        checkInStage?.let(CheckInRules::needsMe) == true &&
            explore?.let(ExploreRules::yourMove) is YourMove.Pick

/** Beyond games: the week, what fills our cups, dates, the bucket list and the repair guide (mockup `.beyond`). */
@Composable
internal fun BeyondSection(
    state: ExploreUiState,
    routes: ExploreRoutes,
    modifier: Modifier = Modifier,
) {
    val extras = state.extras ?: return
    val c = FloveTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        SectionHeader(stringResource(R.string.beyond_title))
        if (!state.checkInFirst) CheckInTile(state, routes)
        SongGameTiles(state, routes)
        TwoTiles(
            {
                BeyondTile(
                    BeyondLook(
                        stringResource(R.string.beyond_cup),
                        cupLine(extras, state.people.partner),
                        Scene.Cup,
                        c.rose,
                        "cup",
                    ),
                    routes.onCup,
                    it,
                )
            },
            {
                val matches = extras.matches.size
                BeyondTile(
                    BeyondLook(
                        stringResource(R.string.beyond_dates),
                        stringResource(R.string.beyond_dates_line),
                        Scene.Picnic,
                        c.amber,
                        "date-ideas",
                        if (matches > 0) pluralStringResource(R.plurals.beyond_matches, matches, matches) else null,
                    ),
                    routes.onDates,
                    it,
                )
            },
        )
        TwoTiles(
            {
                BeyondTile(
                    BeyondLook(
                        stringResource(R.string.beyond_bucket),
                        bucketLine(extras),
                        Scene.Checklist,
                        c.mint,
                        "bucket-list",
                    ),
                    routes.onBucketList,
                    it,
                )
            },
            {
                BeyondTile(
                    BeyondLook(
                        stringResource(R.string.beyond_repair),
                        stringResource(R.string.beyond_repair_line),
                        Scene.Lifebuoy,
                        c.indigo,
                        "repair",
                    ),
                    routes.onRepair,
                    it,
                )
            },
        )
    }
}

/** Two tiles of the same height. */
@Composable
private fun TwoTiles(
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
) = Row(
    Modifier.fillMaxWidth().height(IntrinsicSize.Max),
    horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
) {
    first(Modifier.weight(1f).fillMaxHeight())
    second(Modifier.weight(1f).fillMaxHeight())
}

/** This week's check-in, saying what it waits for. */
@Composable
internal fun CheckInTile(
    state: ExploreUiState,
    routes: ExploreRoutes,
    modifier: Modifier = Modifier,
) {
    val stage = state.checkInStage ?: return
    val partner = state.people.partner
    val checkIn = state.extras?.let(CheckInRules::current)
    val answered = checkIn?.let { CheckInRules.answers(it, state.checkInDraft).size } ?: 0
    val (title, line) =
        checkIn?.lateUntil?.let { lateLines(stage, partner, it) }
            ?: lines(stage, partner, checkIn, answered)
    CheckInCard(
        stringResource(R.string.beyond_checkin),
        title,
        line,
        routes.onCheckIn,
        modifier,
    ) {
        AnsweredFaces(state.people.faces, checkIn?.mineDone == true, checkIn?.partnerDone == true, "")
    }
}

/** Last week's check-in, and until when it can still be done (review M16 H1). */
@Composable
private fun lateLines(
    stage: CheckInStage,
    partner: String,
    until: Instant,
): Pair<String, String> =
    if (stage == CheckInStage.Waiting) {
        stringResource(R.string.beyond_checkin_late_waiting) to
            stringResource(R.string.beyond_checkin_late_waiting_line, partner, weekdayText(until))
    } else {
        stringResource(R.string.beyond_checkin_late) to
            stringResource(R.string.beyond_checkin_late_line, partner, weekdayText(until))
    }

@Composable
private fun lines(
    stage: CheckInStage,
    partner: String,
    checkIn: CheckIn?,
    answered: Int,
): Pair<String, String> =
    when (stage) {
        CheckInStage.Start -> {
            stringResource(R.string.beyond_checkin_start) to stringResource(R.string.beyond_checkin_start_line)
        }

        CheckInStage.Continue -> {
            stringResource(R.string.beyond_checkin_go_on) to
                stringResource(R.string.beyond_checkin_go_on_line, answered, checkIn?.cards?.size ?: 0)
        }

        CheckInStage.PartnerFirst -> {
            stringResource(R.string.beyond_checkin_start) to stringResource(R.string.beyond_checkin_partner, partner)
        }

        CheckInStage.Waiting -> {
            stringResource(R.string.beyond_checkin_waiting) to
                stringResource(R.string.beyond_checkin_waiting_line, partner)
        }

        CheckInStage.Reveal -> {
            stringResource(R.string.beyond_checkin_reveal) to stringResource(R.string.beyond_checkin_reveal_line)
        }

        CheckInStage.Done -> {
            stringResource(R.string.beyond_checkin_done) to stringResource(R.string.beyond_checkin_done_line)
        }
    }

/** "You: Time together". The partner's joins once I have filled in mine. */
@Composable
private fun cupLine(
    extras: ExtrasState,
    partner: String,
): String {
    val mine = extras.cup.mine
    val top = mine?.top3?.firstOrNull()?.let { extras.way(it)?.title }
    return when {
        mine == null && extras.cup.partnerDone -> stringResource(R.string.beyond_cup_partner, partner)
        top != null -> stringResource(R.string.beyond_cup_top, top)
        else -> stringResource(R.string.beyond_cup_line)
    }
}

/** Hum it, Guess the song and Who sent it? (M21D, M21E). A badge says that my partner waits for me. */
@Composable
private fun SongGameTiles(
    state: ExploreUiState,
    routes: ExploreRoutes,
) {
    val c = FloveTheme.colors
    val partner = state.people.partner
    val waits = state.songGames
    val new = stringResource(R.string.beyond_new)
    TwoTiles(
        {
            BeyondTile(
                BeyondLook(
                    stringResource(R.string.beyond_hum),
                    if (waits.hum) {
                        stringResource(R.string.beyond_hum_waiting, partner)
                    } else {
                        stringResource(R.string.beyond_hum_line)
                    },
                    Scene.Hum,
                    c.rose,
                    "hum",
                    new.takeIf { waits.hum },
                ),
                routes.onHum,
                it,
            )
        },
        {
            BeyondTile(
                BeyondLook(
                    stringResource(R.string.beyond_clip),
                    if (waits.clip) {
                        stringResource(R.string.beyond_clip_waiting, partner)
                    } else {
                        stringResource(R.string.beyond_clip_line)
                    },
                    Scene.Record,
                    ActivityType.Music.color,
                    "guess-song",
                    new.takeIf { waits.clip },
                ),
                routes.onClips,
                it,
            )
        },
    )
    BeyondWideTile(
        BeyondLook(
            stringResource(R.string.beyond_who),
            if (waits.who) {
                stringResource(R.string.beyond_who_waiting)
            } else {
                stringResource(R.string.beyond_who_line, partner)
            },
            Scene.WhoSent,
            c.mint,
            "who-sent",
            new.takeIf { waits.who },
        ),
        routes.onWho,
    )
}

@Composable
private fun bucketLine(extras: ExtrasState): String {
    val total = extras.bucket.size
    if (total == 0) return stringResource(R.string.beyond_bucket_line)
    return pluralStringResource(R.plurals.beyond_bucket_count, total, total, extras.bucket.count { it.done })
}
