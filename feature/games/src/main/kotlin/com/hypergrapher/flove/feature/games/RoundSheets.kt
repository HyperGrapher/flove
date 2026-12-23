package com.hypergrapher.flove.feature.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.SkeletonBox
import com.hypergrapher.flove.core.designsystem.ThreadBubble
import com.hypergrapher.flove.core.designsystem.games.StepList
import com.hypergrapher.flove.core.designsystem.games.color
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.ui.games.ComfortSheet
import com.hypergrapher.flove.core.ui.games.GamePremiumSheet
import com.hypergrapher.flove.core.ui.games.ThreadActions
import com.hypergrapher.flove.core.ui.games.ThreadBody
import com.hypergrapher.flove.core.ui.games.ThreadUi
import com.hypergrapher.flove.core.ui.games.WishSheet
import com.hypergrapher.flove.core.ui.games.gameSteps
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.R as UiR

@Composable
internal fun RoundSheets(
    state: RoundUiState,
    viewModel: RoundViewModel,
    routes: RoundRoutes,
) {
    val sheet = state.sheet ?: return
    val partner = state.people.partner
    FloveBottomSheet(viewModel::onCloseSheet) {
        when (sheet) {
            is RoundSheet.Close -> {
                CloseSheet(
                    sheet.confirmEnd,
                    partner,
                    state.busy,
                    onLeave = {
                        viewModel.onCloseSheet()
                        routes.onClose()
                    },
                    onAskEnd = { viewModel.onSheet(RoundSheet.Close(confirmEnd = true)) },
                    onEnd = viewModel::onEndRound,
                    onKeep = viewModel::onCloseSheet,
                )
            }

            RoundSheet.Comfort -> {
                ComfortSheet(
                    state.explore?.myComfort ?: 2,
                    state.explore?.comfort ?: 2,
                    partner,
                    state.comfortFailed,
                    viewModel::onPickComfort,
                    viewModel::onCloseSheet,
                )
            }

            RoundSheet.HowItWorks -> {
                state.type?.let { type ->
                    SheetTitle(stringResource(R.string.round_how_link))
                    StepList(gameSteps(type, partner, state.round?.card?.checkUp == true), type.color)
                }
            }

            RoundSheet.ChooseWish -> {
                WishSheet(experimentWishes(state), state.people, state.busy) { viewModel.onExperiment(it.user) }
            }

            RoundSheet.Opened -> {
                OpenedSheet(state, viewModel)
            }

            is RoundSheet.Thread -> {
                state.round?.prompt(sheet.promptId)?.let { prompt ->
                    ThreadSheet(
                        sheet,
                        prompt,
                        state,
                        ThreadActions(
                            viewModel::onMessage,
                            viewModel::onSend,
                            { viewModel.loadThread(prompt.id) },
                        ),
                    )
                }
            }

            is RoundSheet.DeleteAnswer -> {
                state.round?.prompt(sheet.promptId)?.let { prompt ->
                    DeleteSheet({ viewModel.onDeleteConfirmed(prompt) }, viewModel::onCloseSheet)
                }
            }

            is RoundSheet.Premium -> {
                GamePremiumSheet(
                    sheet.deck,
                    {
                        viewModel.onCloseSheet()
                        routes.onPremium()
                    },
                    viewModel::onCloseSheet,
                )
            }
        }
    }
}

@Composable
private fun SheetTitle(text: String) =
    Text(
        text,
        Modifier.fillMaxWidth().semantics { heading() },
        style = FloveTheme.type.heading,
        color = FloveTheme.colors.text,
    )

@Composable
private fun SheetText(text: String) =
    Text(
        text,
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s2, bottom = FloveTheme.spacing.s5),
        style = FloveTheme.type.body,
        color = FloveTheme.colors.text2,
    )

/** Closing never loses anything; ending the round is the quiet option, and asks once more. */
@Composable
internal fun ColumnScope.CloseSheet(
    confirmEnd: Boolean,
    partner: String,
    busy: Boolean,
    onLeave: () -> Unit,
    onAskEnd: () -> Unit,
    onEnd: () -> Unit,
    onKeep: () -> Unit,
) {
    val full = Modifier.fillMaxWidth()
    if (confirmEnd) {
        SheetTitle(stringResource(R.string.round_end_title))
        SheetText(stringResource(R.string.round_end_text, partner))
        FloveButton(stringResource(R.string.round_end_keep), onKeep, full)
        FloveButton(
            stringResource(R.string.round_close_end),
            onEnd,
            full.padding(top = FloveTheme.spacing.s2),
            variant = FloveButtonVariant.Danger,
            loading = busy,
        )
    } else {
        SheetTitle(stringResource(R.string.round_close_title))
        SheetText(stringResource(R.string.round_close_text))
        FloveButton(stringResource(R.string.round_close_leave), onLeave, full)
        FloveButton(
            stringResource(R.string.round_close_end),
            onAskEnd,
            full.padding(top = FloveTheme.spacing.s2),
            variant = FloveButtonVariant.Ghost,
        )
    }
}

@Composable
internal fun ColumnScope.DeleteSheet(
    onDelete: () -> Unit,
    onKeep: () -> Unit,
) {
    SheetTitle(stringResource(R.string.round_delete_title))
    SheetText(stringResource(R.string.round_delete_text))
    FloveButton(
        stringResource(R.string.round_delete_yes),
        onDelete,
        Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Danger,
        leadingIcon = FloveIcons.Trash2,
    )
    FloveButton(
        stringResource(com.hypergrapher.flove.core.designsystem.R.string.action_cancel),
        onKeep,
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s2),
        variant = FloveButtonVariant.Ghost,
    )
}

@Composable
private fun ColumnScope.OpenedSheet(
    state: RoundUiState,
    viewModel: RoundViewModel,
) {
    val type = state.type ?: return
    SheetTitle(stringResource(R.string.round_already_open))
    Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = FloveTheme.spacing.s3),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        val actions = RoundActions(onReact = viewModel::onReact, onThread = viewModel::onThread)
        state.round
            ?.prompts
            .orEmpty()
            .filter { it.open }
            .forEach { OpenCard(it, type, state, actions) }
    }
}

/** "Tell me more": the card quoted, then our messages about it. */
@Composable
internal fun ColumnScope.ThreadSheet(
    sheet: RoundSheet.Thread,
    prompt: RoundPrompt,
    state: RoundUiState,
    actions: ThreadActions,
) {
    val c = FloveTheme.colors
    val type = state.type ?: return
    val partner = state.people.partner
    Text(
        stringResource(UiR.string.game_tell_more).uppercase(),
        Modifier.fillMaxWidth(),
        style = FloveTheme.type.eyebrow,
        color = c.violetText,
    )
    Text(
        prompt.revealQuestion(type, partner),
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s1).semantics { heading() },
        style = FloveTheme.type.cardTitle,
        color = c.text,
    )
    revealAnswers(type, prompt, partner).take(2).forEach {
        Text(
            it.label + ": " + it.value,
            Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s1),
            style = FloveTheme.type.small,
            color = c.text2,
            maxLines = 2,
        )
    }
    ThreadBody(
        ThreadUi(sheet.messages, sheet.failed, sheet.sending, sheet.sendFailed, state.message),
        partner,
        state.people.myId,
        actions,
    )
}
