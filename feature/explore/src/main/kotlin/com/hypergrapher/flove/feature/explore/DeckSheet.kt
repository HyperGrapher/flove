package com.hypergrapher.flove.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.SkeletonBox
import com.hypergrapher.flove.core.designsystem.games.PromptRow
import com.hypergrapher.flove.core.designsystem.games.TypePlate
import com.hypergrapher.flove.core.model.games.DeckPrompt
import com.hypergrapher.flove.core.model.games.DeckPrompts
import com.hypergrapher.flove.core.model.games.ExploreRules
import com.hypergrapher.flove.core.model.games.GameDeck
import com.hypergrapher.flove.core.ui.games.depthRangeRes
import com.hypergrapher.flove.core.ui.games.nameRes

/** "See prompts" (docs/design/13-explore-games.md §6): what we had, a taste of what is next, and Start. */
@Composable
internal fun ColumnScope.DeckSheet(
    sheet: ExploreSheet.Deck,
    state: ExploreUiState,
    onStart: () -> Unit,
    onRetry: () -> Unit,
    onUnlock: () -> Unit,
    onComfort: () -> Unit,
) {
    val c = FloveTheme.colors
    val deck = sheet.deck
    val size =
        state.explore
            ?.types
            ?.firstOrNull { it.key == deck.typeKey }
            ?.roundSize ?: 0
    Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())) {
        SheetTitle(deck)
        Text(
            listOf(deck.description.trimEnd('.') + ".", stringResource(R.string.explore_sheet_text, size))
                .filter { it.length > 1 }
                .joinToString(" "),
            Modifier.padding(top = FloveTheme.spacing.s3),
            style = FloveTheme.type.small,
            color = c.text2,
        )
        val prompts = sheet.prompts
        when {
            prompts != null -> {
                Prompts(prompts)
            }

            sheet.failed -> {
                Text(
                    stringResource(R.string.explore_sheet_failed),
                    Modifier.padding(top = FloveTheme.spacing.s4),
                    style = FloveTheme.type.small,
                    color = c.text2,
                )
                FloveButton(
                    stringResource(R.string.explore_retry),
                    onRetry,
                    Modifier.padding(top = FloveTheme.spacing.s2),
                    variant = FloveButtonVariant.Tonal,
                )
            }

            else -> {
                repeat(SKELETONS) {
                    SkeletonBox(
                        Modifier
                            .padding(top = FloveTheme.spacing.s3)
                            .fillMaxWidth()
                            .height(FloveTheme.spacing.s8),
                    )
                }
            }
        }
    }
    DeckAction(deck, state, onStart, onUnlock, onComfort)
}

/** What this deck offers now: start it, open it with Premium, or go deeper first. */
@Composable
private fun DeckAction(
    deck: GameDeck,
    state: ExploreUiState,
    onStart: () -> Unit,
    onUnlock: () -> Unit,
    onComfort: () -> Unit,
) {
    val button = Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s4)
    if (deck.freeFrom != null || (!deck.playable && deck.opensAt != null)) {
        Text(
            seenLine(deck),
            Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s4),
            style = FloveTheme.type.small,
            color = FloveTheme.colors.text2,
            textAlign = TextAlign.Center,
        )
    }
    if (!deck.playable && deck.opensAt != null) {
        FloveButton(
            stringResource(R.string.explore_cd_comfort),
            onComfort,
            button,
            variant = FloveButtonVariant.Tonal,
            leadingIcon = FloveIcons.SlidersHorizontal,
        )
    } else if (ExploreRules.canStart(deck, state.explore?.premium == true)) {
        FloveButton(
            stringResource(R.string.explore_start),
            onStart,
            button,
            leadingIcon = FloveIcons.Play,
            loading = state.starting == deck.key,
            enabled = deck.playable,
        )
    } else {
        FloveButton(
            stringResource(R.string.explore_unlock_premium),
            onUnlock,
            button,
            variant = FloveButtonVariant.Premium,
            leadingIcon = FloveIcons.Crown,
        )
    }
}

@Composable
private fun SheetTitle(deck: GameDeck) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        val type = deck.type
        type?.let { TypePlate(it, animate = true) }
        Column(Modifier.weight(1f)) {
            Text(deck.title, style = FloveTheme.type.heading, color = FloveTheme.colors.text)
            Text(
                listOfNotNull(
                    type?.let { stringResource(it.nameRes) },
                    stringResource(depthRangeRes(deck.minDepth, deck.maxDepth)),
                    pluralStringResource(R.plurals.explore_sheet_prompts, deck.total, deck.total),
                ).joinToString(" · "),
                style = FloveTheme.type.caption,
                color = FloveTheme.colors.text2,
            )
        }
    }
}

@Composable
private fun Prompts(prompts: DeckPrompts) {
    val c = FloveTheme.colors
    PromptGroup(stringResource(R.string.explore_sheet_next_title), prompts.teasers, seen = false)
    if (prompts.remaining > 0) {
        Text(
            pluralStringResource(R.plurals.explore_sheet_more, prompts.remaining, prompts.remaining),
            Modifier.padding(top = FloveTheme.spacing.s2),
            style = FloveTheme.type.small,
            color = c.text2,
        )
    }
    PromptGroup(stringResource(R.string.explore_sheet_seen_title), prompts.seen, seen = true)
}

@Composable
private fun PromptGroup(
    title: String,
    rows: List<DeckPrompt>,
    seen: Boolean,
) {
    if (rows.isEmpty()) return
    Text(
        title.uppercase(),
        Modifier.padding(top = FloveTheme.spacing.s4),
        style = FloveTheme.type.eyebrow,
        color = FloveTheme.colors.text2,
    )
    val state = stringResource(if (seen) R.string.explore_sheet_seen else R.string.explore_sheet_unseen)
    rows.forEachIndexed { i, row ->
        if (i > 0) HorizontalDivider(color = FloveTheme.colors.line)
        PromptRow(row.text, row.depth, seen, state)
    }
}

private const val SKELETONS = 4
