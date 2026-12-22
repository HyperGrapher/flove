package com.hypergrapher.flove.feature.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.games.FoldCard
import com.hypergrapher.flove.core.designsystem.games.ResultHeading
import com.hypergrapher.flove.core.designsystem.games.color
import com.hypergrapher.flove.core.designsystem.games.icon
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.model.games.RoundRules
import com.hypergrapher.flove.core.ui.games.RatingLabels
import com.hypergrapher.flove.core.ui.games.partner

/** Wishes and ratings: only what I said myself, with nothing about the partner's side. */
@Composable
internal fun OwnAnswers(
    round: GameRound,
    state: RoundUiState,
    actions: RoundActions,
    modifier: Modifier,
) {
    val answered = round.prompts.filter { it.mine[RoundPrompt.ROLE_SELF]?.value != null }
    if (answered.isEmpty()) return
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val partner = state.people.partner
    Section(modifier) {
        ResultHeading(
            FloveIcons.Lock,
            stringResource(R.string.round_sec_own),
            FloveTheme.colors.text2,
            note = stringResource(R.string.round_sec_own_note, partner),
        )
        answered.forEach { prompt ->
            val expanded = open == prompt.id
            FoldCard(
                prompt.question(partner),
                optionIcon(prompt.body.icon),
                FloveTheme.colors.text2,
                expanded,
                stringResource(if (expanded) R.string.round_expanded else R.string.round_collapsed),
                { open = if (expanded) null else prompt.id },
            ) {
                Text(
                    prompt.ownWords(partner),
                    style = FloveTheme.type.label,
                    color = FloveTheme.colors.text,
                )
                OwnAnswer(prompt, state, actions)
            }
        }
    }
}

@Composable
private fun RoundPrompt.ownWords(partner: String): String {
    val rating = mine[RoundPrompt.ROLE_SELF]?.value?.n?.takeIf { kind == RoundRules.KIND_AREA }
    return rating?.let { RatingLabels.getOrNull(it - 1) }?.let { stringResource(it) }
        ?: body.words(mine[RoundPrompt.ROLE_SELF], true, partner)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OwnAnswer(
    prompt: RoundPrompt,
    state: RoundUiState,
    actions: RoundActions,
) {
    val mine = prompt.mine.values.filter { it.value != null }
    if (mine.isEmpty()) return
    val private = mine.all { it.private }
    Column(
        Modifier.padding(top = FloveTheme.spacing.s2),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        ) {
            FloveChip(
                stringResource(R.string.round_private),
                private,
                { actions.onKeepPrivate(prompt, !private) },
                icon = FloveIcons.EyeOff,
            )
            FloveChip(
                stringResource(R.string.round_delete),
                false,
                { actions.onSheet(RoundSheet.DeleteAnswer(prompt.id)) },
                icon = FloveIcons.Trash2,
            )
        }
        if (private) {
            Text(
                stringResource(R.string.round_private_note, state.people.partner),
                style = FloveTheme.type.caption,
                color = FloveTheme.colors.text2,
            )
        }
    }
}
