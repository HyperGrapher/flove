package com.hypergrapher.flove.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.LakeCard
import com.hypergrapher.flove.core.designsystem.LocalWindowClass
import com.hypergrapher.flove.core.designsystem.QuestionDeck
import com.hypergrapher.flove.core.designsystem.StepAvatar
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.model.TodayCardState

/**
 * Home's "Today's questions": the hero's sky, today's hand of cards, what the day asks of me in one line, and at the
 * foot how far each of us is beside the one button that follows the state.
 */
@Composable
internal fun TodayCard(
    state: HomeUiState,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val sizes = FloveTheme.sizes
    val today = state.today
    val deck = if (LocalWindowClass.current.compact) sizes.deckCardSmall else sizes.deckCard
    // review M19 L6: with large text the words need the whole width, so the hand lies above them
    val stacked = LocalDensity.current.fontScale > LARGE_TEXT
    LakeCard(modifier.fillMaxWidth(), onClick = onOpen) {
        if (!stacked && !today?.cards.isNullOrEmpty()) {
            QuestionDeck(
                today.cards,
                Modifier.align(Alignment.TopEnd).offset(x = spacing.s3, y = -spacing.s1),
                width = deck,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s6)) {
            if (stacked && !today?.cards.isNullOrEmpty()) {
                QuestionDeck(today.cards, Modifier.align(Alignment.CenterHorizontally), width = deck)
            }
            Column(
                Modifier.padding(end = if (stacked) 0.dp else deck - spacing.s2),
                verticalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                Text(
                    stringResource(R.string.today_card_title).uppercase(),
                    style = FloveTheme.type.eyebrow,
                    color = colors.violetText,
                )
                Text(
                    if (today ==
                        null
                    ) {
                        stringResource(R.string.today_card_loading)
                    } else {
                        headline(today, state.partnerName)
                    },
                    style = FloveTheme.type.heading,
                    color = colors.text,
                    minLines = 2,
                )
            }
            if (today != null) Foot(state, today, onOpen)
        }
    }
}

private const val LARGE_TEXT = 1.3f

@Composable
private fun Foot(
    state: HomeUiState,
    today: TodayCardUi,
    onOpen: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1),
    ) {
        StepAvatar(
            state.myName,
            AvatarTone.Me,
            today.myCount,
            today.total,
            stringResource(R.string.today_card_steps_you, today.myCount, today.total),
            image = state.myAvatar.toAvatarImage(),
        )
        StepAvatar(
            state.partnerName,
            AvatarTone.Partner,
            today.partnerCount,
            today.total,
            stringResource(R.string.today_card_steps_partner, state.partnerName, today.partnerCount, today.total),
            image = state.partnerAvatar.toAvatarImage(),
        )
        val (label, variant) = cardAction(today.state, state.partnerName)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            FloveButton(label, onOpen, variant = variant, size = FloveButtonSize.Small)
        }
    }
}

@Composable
private fun headline(
    today: TodayCardUi,
    partnerName: String,
): String {
    val partnerDone = today.total > 0 && today.partnerCount == today.total
    return when (today.state) {
        TodayCardState.Start if partnerDone -> {
            stringResource(R.string.today_card_head_your_turn, partnerName)
        }

        TodayCardState.Start -> {
            pluralStringResource(R.plurals.today_card_head_start, today.total, today.total)
        }

        is TodayCardState.Continue -> {
            (today.total - today.myCount).let {
                pluralStringResource(R.plurals.today_card_head_left, it, it)
            }
        }

        TodayCardState.WaitingForPartner -> {
            stringResource(R.string.today_card_head_waiting)
        }

        TodayCardState.SeeAnswers -> {
            stringResource(R.string.today_card_head_done)
        }
    }
}

@Composable
private fun cardAction(
    state: TodayCardState,
    partnerName: String,
): Pair<String, FloveButtonVariant> =
    when (state) {
        TodayCardState.Start -> {
            stringResource(R.string.today_card_start) to FloveButtonVariant.Primary
        }

        is TodayCardState.Continue -> {
            stringResource(R.string.today_card_continue) to FloveButtonVariant.Primary
        }

        TodayCardState.SeeAnswers -> {
            stringResource(R.string.today_card_see_answers) to FloveButtonVariant.Primary
        }

        TodayCardState.WaitingForPartner -> {
            stringResource(R.string.today_card_waiting, partnerName) to FloveButtonVariant.Tonal
        }
    }
