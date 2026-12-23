package com.hypergrapher.flove.feature.questions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.DeckCard
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.LakeCard
import com.hypergrapher.flove.core.designsystem.LakeView
import com.hypergrapher.flove.core.designsystem.LocalWindowClass
import com.hypergrapher.flove.core.designsystem.QuestionDeck
import com.hypergrapher.flove.core.designsystem.StepAvatar
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.toAvatarImage

/** The head of the page: the day's hand of cards between the two of us, over the lake. */
@Composable
internal fun QuestionsHero(state: QuestionsUiState) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val sizes = FloveTheme.sizes
    val total = state.total
    LakeCard(Modifier.fillMaxWidth().cardIn(0), view = LakeView.Horizon) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Side(
                    initial = state.myName,
                    tone = AvatarTone.Me,
                    done = state.myCount,
                    total = total,
                    label = stringResource(R.string.questions_hero_you_steps, state.myCount, total),
                    image = state.myAvatar,
                )
                QuestionDeck(
                    state.set
                        ?.items
                        .orEmpty()
                        .map { DeckCard(it.kind, it.mine, it.theirs) },
                    width = if (LocalWindowClass.current.compact) sizes.deckCardSmall else sizes.deckHero,
                )
                Side(
                    initial = state.partnerName,
                    tone = AvatarTone.Partner,
                    done = state.partnerCount,
                    total = total,
                    label =
                        stringResource(R.string.questions_hero_partner, state.partnerName, state.partnerCount, total),
                    image = state.partnerAvatar,
                )
            }
            Text(
                headline(state),
                style = FloveTheme.type.heading,
                color = colors.text,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.questions_hero_hint),
                style = FloveTheme.type.small,
                color = colors.violetText,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Side(
    initial: String,
    tone: AvatarTone,
    done: Int,
    total: Int,
    label: String,
    image: com.hypergrapher.flove.core.model.AvatarLink?,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        StepAvatar(initial, tone, done, total, label, size = AvatarSize.Md, image = image.toAvatarImage())
        // the face already says it to a screen reader
        Text(
            stringResource(R.string.questions_count, done, total),
            Modifier.clearAndSetSemantics {},
            style = FloveTheme.type.caption,
            color = FloveTheme.colors.text2,
        )
    }
}

@Composable
private fun headline(state: QuestionsUiState): String {
    val left = state.total - state.myCount
    return when {
        left == 0 && state.partnerCount == state.total -> stringResource(R.string.questions_head_done)
        left == 0 -> stringResource(R.string.questions_head_waiting, state.partnerName)
        state.myCount > 0 -> pluralStringResource(R.plurals.questions_head_left, left, left)
        state.partnerCount == state.total -> stringResource(R.string.questions_head_your_turn, state.partnerName)
        else -> stringResource(R.string.questions_head_start)
    }
}
