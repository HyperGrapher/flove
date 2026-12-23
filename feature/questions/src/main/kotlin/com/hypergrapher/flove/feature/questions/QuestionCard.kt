package com.hypergrapher.flove.feature.questions

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.AnswerOption
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarPair
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.CardFoot
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTextArea
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.ThumbTile
import com.hypergrapher.flove.core.designsystem.TonePill
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.designsystem.scene
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.model.CardState
import com.hypergrapher.flove.core.model.DailyItem
import com.hypergrapher.flove.core.model.QuestionKind
import com.hypergrapher.flove.core.model.cardState
import com.hypergrapher.flove.core.model.withPartner

/**
 * One question. Closed, it shows its kind's scene and, at the foot, which of us answered; the one being answered
 * opens up, its scene steps aside for the answers. A card I answered alone waits with its light turned down.
 */
@Composable
internal fun QuestionCard(
    item: DailyItem,
    state: QuestionsUiState,
    actions: QuestionsActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val cardState = item.cardState
    val editing = cardState == CardState.Open && state.expanded == item.position
    val open: (() -> Unit)? =
        when {
            cardState == CardState.Revealed -> ({ actions.onOpenReveal(item.itemId) })
            cardState == CardState.Open && !editing -> ({ actions.onExpand(item.position) })
            else -> null
        }
    FloveCard(
        modifier.fillMaxWidth(),
        accent = item.kind.color,
        edge = editing,
        onClick = open,
    ) {
        Column(
            Modifier.animateContentSize(tween(FloveMotion.MEDIUM, easing = FloveMotion.standard)),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            CardHeader(item, cardState, state.partnerName)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                Text(
                    item.prompt.withPartner(state.partnerName),
                    Modifier.weight(1f),
                    style = if (editing) FloveTheme.type.heading else FloveTheme.type.section,
                    color = FloveTheme.colors.text,
                )
                if (!editing) {
                    SceneArt(
                        item.kind.scene,
                        Modifier.alpha(if (cardState == CardState.Waiting) ASLEEP else 1f),
                        size = FloveTheme.sizes.sceneSmall,
                        animate = cardState != CardState.Waiting,
                    )
                }
            }
            if (editing) AnswerEditor(item, state, actions) else Foot(item, state, actions)
        }
    }
}

private const val ASLEEP = 0.45f

@Composable
private fun CardHeader(
    item: DailyItem,
    state: CardState,
    partnerName: String,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
        TonePill(kindLabel(item.kind), item.kind.icon, item.kind.color)
        val status =
            when {
                state == CardState.Revealed -> {
                    Triple(FloveIcons.CheckCheck, stringResource(R.string.question_status_revealed), colors.mint)
                }

                state == CardState.Waiting -> {
                    Triple(
                        FloveIcons.Hourglass,
                        stringResource(R.string.question_status_waiting, partnerName),
                        colors.text3,
                    )
                }

                item.theirs -> {
                    Triple(
                        FloveIcons.Check,
                        stringResource(R.string.question_status_partner_answered, partnerName),
                        colors.rose,
                    )
                }

                else -> {
                    null
                }
            }
        if (status != null) {
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.s1, Alignment.End),
            ) {
                Icon(status.first, contentDescription = null, Modifier.size(spacing.s4), tint = status.third)
                Text(status.second, style = FloveTheme.type.caption, color = colors.text2)
            }
        }
    }
}

@Composable
private fun Foot(
    item: DailyItem,
    state: QuestionsUiState,
    actions: QuestionsActions,
) {
    val partner = state.partnerName
    CardFoot {
        Faces(item, state)
        val text =
            when (item.cardState) {
                CardState.Revealed -> stringResource(R.string.question_foot_revealed)
                CardState.Waiting -> stringResource(R.string.question_foot_waiting, partner)
                CardState.Open if item.theirs -> stringResource(R.string.question_foot_partner, partner)
                CardState.Open -> stringResource(R.string.question_foot_open)
            }
        Text(text, Modifier.weight(1f), style = FloveTheme.type.small, color = FloveTheme.colors.text2)
        when (item.cardState) {
            CardState.Revealed -> {
                FloveButton(
                    stringResource(R.string.question_see_answers),
                    { actions.onOpenReveal(item.itemId) },
                    variant = FloveButtonVariant.Tonal,
                    size = FloveButtonSize.Small,
                )
            }

            CardState.Open -> {
                FloveButton(
                    stringResource(R.string.question_answer),
                    { actions.onExpand(item.position) },
                    variant = FloveButtonVariant.Tonal,
                    size = FloveButtonSize.Small,
                )
            }

            CardState.Waiting -> {
                Icon(
                    FloveIcons.Lock,
                    contentDescription = null,
                    Modifier.size(FloveTheme.spacing.s4),
                    tint = FloveTheme.colors.text3,
                )
            }
        }
    }
}

/** Whose answers are on this card: only the faces of those who answered. */
@Composable
private fun Faces(
    item: DailyItem,
    state: QuestionsUiState,
) {
    val mine = state.myAvatar.toAvatarImage()
    val theirs = state.partnerAvatar.toAvatarImage()
    when {
        item.mine && item.theirs -> {
            AvatarPair(state.myName, state.partnerName, size = AvatarSize.Xs, myImage = mine, partnerImage = theirs)
        }

        item.mine -> {
            Avatar(state.myName, size = AvatarSize.Xs, tone = AvatarTone.Me, image = mine)
        }

        item.theirs -> {
            Avatar(state.partnerName, size = AvatarSize.Xs, tone = AvatarTone.Partner, image = theirs)
        }
    }
}

@Composable
private fun AnswerEditor(
    item: DailyItem,
    state: QuestionsUiState,
    actions: QuestionsActions,
) {
    val spacing = FloveTheme.spacing
    val drafts = state.drafts
    val error = state.errors[item.itemId]
    val tone = item.kind.color
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
        when (item.kind) {
            QuestionKind.Guess, QuestionKind.PickOne -> {
                // review M19 L4: one group, so a screen reader says "1 of 3"
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
                    item.options.forEachIndexed { index, option ->
                        AnswerOption(
                            option,
                            index,
                            drafts.choices[item.itemId] == index,
                            tone,
                            { actions.onChoice(item.itemId, index) },
                        )
                    }
                }
            }

            QuestionKind.YesNo -> {
                Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(spacing.s3)) {
                    ThumbTile(
                        stringResource(R.string.question_yes),
                        FloveIcons.ThumbsUp,
                        drafts.choices[item.itemId] == 0,
                        tone,
                        { actions.onChoice(item.itemId, 0) },
                    )
                    ThumbTile(
                        stringResource(R.string.question_no),
                        FloveIcons.ThumbsDown,
                        drafts.choices[item.itemId] == 1,
                        tone,
                        { actions.onChoice(item.itemId, 1) },
                    )
                }
            }

            QuestionKind.Write -> {
                WrittenAnswer(item, drafts, actions)
            }
        }
        if (error != null) {
            Text(
                questionErrorText(error, state.partnerName),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.error,
            )
        }
        Box(Modifier.padding(top = spacing.s2)) {
            FloveButton(
                text = stringResource(R.string.question_submit),
                onClick = { actions.onSubmit(item) },
                modifier = Modifier.fillMaxWidth(),
                enabled = drafts.canSubmit(item),
                loading = item.itemId in state.submitting,
            )
        }
    }
}

@Composable
private fun WrittenAnswer(
    item: DailyItem,
    drafts: QuestionDrafts,
    actions: QuestionsActions,
) {
    // M15: the text lives in the field (saved across process death) and is handed to the
    // view model as it changes, so typing never round-trips through a StateFlow.
    var text by rememberSaveable(item.itemId) { mutableStateOf(drafts.texts[item.itemId].orEmpty()) }
    LaunchedEffect(item.itemId) {
        if (text != drafts.texts[item.itemId].orEmpty()) actions.onText(item.itemId, text)
    }
    FloveTextArea(
        value = text,
        onValueChange = {
            text = it
            actions.onText(item.itemId, it)
        },
        label = stringResource(R.string.question_write_label),
        placeholder = stringResource(R.string.question_write_hint),
        maxLength = MAX_ANSWER_LENGTH,
    )
}

private const val MAX_ANSWER_LENGTH = 1000
