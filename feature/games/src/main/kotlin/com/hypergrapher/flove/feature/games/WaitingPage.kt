package com.hypergrapher.flove.feature.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.games.NotedHeader
import com.hypergrapher.flove.core.designsystem.games.SealedStack
import com.hypergrapher.flove.core.designsystem.games.WaitingOrbit
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.partner

/** Every card has my answer. One tap hands the turn over; until then I can look back. */
@Composable
internal fun ReadyPage(
    round: GameRound,
    type: GameType,
    state: RoundUiState,
    actions: RoundActions,
) {
    val partner = state.people.partner
    RoundFrame(
        round.card.title,
        stringResource(R.string.round_sub_ready),
        actions,
        footer = {
            FloveButton(
                stringResource(R.string.round_finish),
                actions.onFinish,
                Modifier.fillMaxWidth(),
                leadingIcon = FloveIcons.Check,
            )
            FloveButton(
                stringResource(R.string.round_look_back),
                actions.onBack,
                Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Ghost,
            )
        },
        centered = true,
    ) {
        WaitingOrbit(type, state.people.faces, Modifier.align(Alignment.CenterHorizontally))
        Headline(
            stringResource(R.string.round_ready_title),
            stringResource(
                when {
                    type == GameType.DeepTalk -> R.string.round_ready_text_deep

                    // nothing is flipped in Wish List and the check-up (H1)
                    round.card.sharedOnly && round.card.partnerFinishedAt != null -> R.string.round_ready_text_shared

                    round.card.sharedOnly -> R.string.round_ready_text_open_shared

                    round.card.partnerFinishedAt != null -> R.string.round_ready_text_reveal

                    else -> R.string.round_ready_text_open
                },
                partner,
            ),
        )
        if (!round.card.sharedOnly) {
            SealedStack(
                round.prompts.size,
                Modifier.align(Alignment.CenterHorizontally).padding(vertical = FloveTheme.spacing.s2),
            )
        }
    }
}

/** My turn is over (docs/design/13-explore-games.md §7.3): sealed until the partner has played, with one kind nudge. */
@Composable
internal fun WaitingPage(
    round: GameRound,
    type: GameType,
    state: RoundUiState,
    actions: RoundActions,
) {
    val partner = state.people.partner
    val card = round.card
    val left = (card.size - card.partnerDone).coerceAtLeast(0)
    val opening = card.partnerFinishedAt != null
    RoundFrame(
        card.title,
        stringResource(R.string.round_sub_waiting, partner),
        actions,
        footer = {
            FloveButton(
                stringResource(R.string.round_leave),
                actions.onLeave,
                Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Tonal,
            )
        },
        centered = true,
    ) {
        WaitingOrbit(type, state.people.faces, Modifier.align(Alignment.CenterHorizontally))
        if (opening) {
            Headline(stringResource(R.string.round_wait_opening), stringResource(R.string.round_wait_opening_text))
        } else {
            Headline(
                stringResource(R.string.round_wait_title),
                when {
                    card.perPrompt -> stringResource(R.string.round_wait_text_deep, partner)
                    card.sharedOnly -> stringResource(R.string.round_wait_text_shared, partner)
                    else -> stringResource(R.string.round_wait_text, partner, left)
                },
            )
        }
        if (!card.sharedOnly) {
            SealedStack(
                round.prompts.count {
                    !it.open
                },
                Modifier.align(Alignment.CenterHorizontally).padding(vertical = FloveTheme.spacing.s2),
            )
        }
        if (!opening) NudgeRows(card.canNudge, partner, actions)
        val open = round.prompts.filter { it.open }
        if (open.isNotEmpty()) {
            NotedHeader(
                stringResource(R.string.round_already_open),
                null,
                Modifier.padding(top = FloveTheme.spacing.s4),
            )
            open.forEach { OpenCard(it, type, state, actions) }
        }
    }
}

@Composable
private fun NudgeRows(
    canNudge: Boolean,
    partner: String,
    actions: RoundActions,
) {
    ListGroup(Modifier.padding(top = FloveTheme.spacing.s2)) {
        ListRow(
            stringResource(R.string.round_wait_tell),
            icon = FloveIcons.Bell,
            subtitle = stringResource(R.string.round_wait_tell_text, partner),
        )
        ListRow(
            if (canNudge) stringResource(R.string.round_nudge, partner) else stringResource(R.string.round_nudged),
            icon = FloveIcons.HandHeart,
            subtitle = stringResource(if (canNudge) R.string.round_nudge_text else R.string.round_nudged_text),
            divider = false,
            onClick = actions.onNudge.takeIf { canNudge },
        )
    }
}

@Composable
private fun ColumnScope.Headline(
    title: String,
    text: String,
) {
    Column(
        Modifier.fillMaxWidth().align(Alignment.CenterHorizontally),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        Text(
            title,
            Modifier.semantics { heading() },
            style = FloveTheme.type.gameTitle,
            color = FloveTheme.colors.text,
            textAlign = TextAlign.Center,
        )
        Text(text, style = FloveTheme.type.body, color = FloveTheme.colors.text2, textAlign = TextAlign.Center)
    }
}
