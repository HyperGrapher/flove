package com.hypergrapher.flove.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.games.AnsweredFaces
import com.hypergrapher.flove.core.designsystem.games.BeyondLook
import com.hypergrapher.flove.core.designsystem.games.BeyondTile
import com.hypergrapher.flove.core.designsystem.games.CheckInCard
import com.hypergrapher.flove.core.model.games.CheckInRules
import com.hypergrapher.flove.core.model.games.CheckInStage
import com.hypergrapher.flove.core.model.games.ExploreRules
import com.hypergrapher.flove.core.model.games.ExtrasState
import com.hypergrapher.flove.core.model.games.YourMove
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.partner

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
        Pair(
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
        Pair(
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
private fun Pair(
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
        when (stage) {
            CheckInStage.Start -> {
                R.string.beyond_checkin_start to stringResource(R.string.beyond_checkin_start_line)
            }

            CheckInStage.Continue -> {
                R.string.beyond_checkin_go_on to
                    stringResource(R.string.beyond_checkin_go_on_line, answered, checkIn?.cards?.size ?: 0)
            }

            CheckInStage.PartnerFirst -> {
                R.string.beyond_checkin_start to stringResource(R.string.beyond_checkin_partner, partner)
            }

            CheckInStage.Waiting -> {
                R.string.beyond_checkin_waiting to stringResource(R.string.beyond_checkin_waiting_line, partner)
            }

            CheckInStage.Reveal -> {
                R.string.beyond_checkin_reveal to stringResource(R.string.beyond_checkin_reveal_line)
            }

            CheckInStage.Done -> {
                R.string.beyond_checkin_done to stringResource(R.string.beyond_checkin_done_line)
            }
        }
    CheckInCard(
        stringResource(R.string.beyond_checkin),
        stringResource(title),
        line,
        routes.onCheckIn,
        modifier,
    ) {
        AnsweredFaces(state.people.faces, checkIn?.mineDone == true, checkIn?.partnerDone == true, "")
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

@Composable
private fun bucketLine(extras: ExtrasState): String {
    val total = extras.bucket.size
    if (total == 0) return stringResource(R.string.beyond_bucket_line)
    return pluralStringResource(R.plurals.beyond_bucket_count, total, total, extras.bucket.count { it.done })
}
