package com.hypergrapher.flove.feature.questions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextArea
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.OptionRow
import com.hypergrapher.flove.core.designsystem.ProgressRing
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.designsystem.isScrolledPastTopBarThreshold
import com.hypergrapher.flove.core.model.CardState
import com.hypergrapher.flove.core.model.DailyItem
import com.hypergrapher.flove.core.model.QuestionKind
import com.hypergrapher.flove.core.model.cardState
import com.hypergrapher.flove.core.model.withPartner
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Everything the Questions screen can do; the view model and the screenshot tests both provide one. */
class QuestionsActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onExpand: (Int) -> Unit = {},
    val onChoice: (String, Int) -> Unit = { _, _ -> },
    val onText: (String, String) -> Unit = { _, _ -> },
    val onSubmit: (DailyItem) -> Unit = {},
    val onOpenReveal: (String) -> Unit = {},
    val onOpenHistory: () -> Unit = {},
)

@Composable
fun QuestionsContent(
    state: QuestionsUiState,
    actions: QuestionsActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val scroll = rememberScrollState()
    val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    val dayStart = LocalTime.ofSecondOfDay(state.dayStartMinutes * SECONDS_PER_MINUTE.toLong()).format(timeFormat)
    // M14: the keyboard pushes the card up instead of covering the answer and Submit.
    Column(modifier.fillMaxSize().background(FloveTheme.colors.bg).imePadding()) {
        FloveTopBar(
            title = stringResource(R.string.questions_title),
            subtitle = stringResource(R.string.questions_day_changes, dayStart),
            scrolled = scroll.isScrolledPastTopBarThreshold(),
            onBack = actions.onBack,
            actions = {
                FloveIconButton(
                    FloveIcons.History,
                    stringResource(R.string.questions_history_cd),
                    actions.onOpenHistory,
                )
            },
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = spacing.screen)
                .navigationBarsPadding()
                .padding(bottom = spacing.s8),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            when {
                state.set != null -> {
                    QuestionList(state, actions)
                }

                state.loadFailed -> {
                    LoadFailed(actions.onRetry)
                }

                else -> {
                    Text(
                        stringResource(R.string.questions_loading),
                        style = FloveTheme.type.body,
                        color = FloveTheme.colors.text2,
                    )
                }
            }
        }
    }
}

private const val SECONDS_PER_MINUTE = 60

@Composable
private fun LoadFailed(onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        Text(
            stringResource(R.string.questions_load_failed),
            style = FloveTheme.type.body,
            color = FloveTheme.colors.text2,
        )
        FloveButton(stringResource(R.string.questions_retry), onRetry, variant = FloveButtonVariant.Tonal)
    }
}

@Composable
private fun QuestionList(
    state: QuestionsUiState,
    actions: QuestionsActions,
) {
    val set = state.set ?: return
    Hero(state)
    set.items.forEach { item ->
        QuestionCard(
            item = item,
            partnerName = state.partnerName,
            expanded = state.expanded == item.position,
            drafts = state.drafts,
            submitting = item.itemId in state.submitting,
            error = state.errors[item.itemId],
            actions = actions,
        )
    }
}

@Composable
private fun Hero(state: QuestionsUiState) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val total = state.total
    FloveCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s4), verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(
                progress =
                    if (total ==
                        0
                    ) {
                        0f
                    } else {
                        state.myCount.toFloat() / total
                    },
                size = spacing.s10 + spacing.s10,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.questions_hero_you, state.myCount, total),
                        style = FloveTheme.type.label,
                        color = colors.text,
                    )
                    Text(
                        stringResource(R.string.questions_hero_you_label),
                        style = FloveTheme.type.caption,
                        color = colors.text3,
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.s1)) {
                val title =
                    when {
                        state.myCount == 0 -> {
                            stringResource(R.string.questions_hero_title_start)
                        }

                        state.myCount < total -> {
                            stringResource(
                                R.string.questions_hero_title_progress,
                                state.myCount,
                                total,
                            )
                        }

                        else -> {
                            stringResource(R.string.questions_hero_title_done, total)
                        }
                    }
                Text(title, style = FloveTheme.type.section, color = colors.text)
                Text(
                    stringResource(R.string.questions_hero_partner, state.partnerName, state.partnerCount, total),
                    style = FloveTheme.type.small,
                    color = colors.text2,
                )
                Text(
                    stringResource(R.string.questions_hero_hint),
                    style = FloveTheme.type.caption,
                    color = colors.text3,
                )
            }
        }
    }
}

@Composable
internal fun QuestionCard(
    item: DailyItem,
    partnerName: String,
    expanded: Boolean,
    drafts: QuestionDrafts,
    submitting: Boolean,
    error: com.hypergrapher.flove.core.common.FloveError?,
    actions: QuestionsActions,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val state = item.cardState
    val tone = item.kind.color
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    val open = state == CardState.Open
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .alpha(if (state == CardState.Waiting) DIMMED_ALPHA else 1f)
                .clip(shape)
                .background(colors.card)
                .border(1.dp, if (open && expanded) tone.copy(alpha = ACTIVE_BORDER_ALPHA) else colors.line, shape)
                .then(if (open && !expanded) Modifier.clickable { actions.onExpand(item.position) } else Modifier)
                .padding(spacing.s4),
        verticalArrangement = Arrangement.spacedBy(spacing.s3),
    ) {
        CardHeader(item, state, partnerName, tone)
        Text(item.prompt.withPartner(partnerName), style = FloveTheme.type.section, color = colors.text)
        when {
            state == CardState.Revealed -> {
                FloveButton(
                    stringResource(R.string.question_see_answers),
                    { actions.onOpenReveal(item.itemId) },
                    variant = FloveButtonVariant.Tonal,
                    size = com.hypergrapher.flove.core.designsystem.FloveButtonSize.Small,
                )
            }

            state == CardState.Waiting -> {
                Text(
                    stringResource(R.string.question_locked_hint, partnerName),
                    style = FloveTheme.type.small,
                    color = colors.text2,
                )
            }

            !expanded -> {
                Text(
                    stringResource(R.string.question_tap_to_answer),
                    style = FloveTheme.type.small,
                    color = colors.text3,
                )
            }

            else -> {
                AnswerEditor(item, drafts, submitting, error, partnerName, actions)
            }
        }
    }
}

private const val DIMMED_ALPHA = 0.72f
private const val ACTIVE_BORDER_ALPHA = 0.6f

@Composable
private fun CardHeader(
    item: DailyItem,
    state: CardState,
    partnerName: String,
    tone: androidx.compose.ui.graphics.Color,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
        Icon(item.kind.icon, contentDescription = null, tint = tone, modifier = Modifier.size(spacing.s4))
        Text(kindLabel(item.kind), style = FloveTheme.type.eyebrow, color = tone)
        Box(Modifier.weight(1f))
        val (icon, text) =
            when (state) {
                CardState.Revealed -> {
                    FloveIcons.CheckCheck to stringResource(R.string.question_status_revealed)
                }

                CardState.Waiting -> {
                    FloveIcons.Lock to stringResource(R.string.question_status_waiting, partnerName)
                }

                CardState.Open -> {
                    if (item.theirs) {
                        FloveIcons.Check to
                            stringResource(R.string.question_status_partner_answered, partnerName)
                    } else {
                        null to null
                    }
                }
            }
        if (icon != null && text != null) {
            Icon(icon, contentDescription = null, tint = colors.text2, modifier = Modifier.size(spacing.s4))
            Text(text, style = FloveTheme.type.caption, color = colors.text2)
        }
    }
}

@Composable
private fun AnswerEditor(
    item: DailyItem,
    drafts: QuestionDrafts,
    submitting: Boolean,
    error: com.hypergrapher.flove.core.common.FloveError?,
    partnerName: String,
    actions: QuestionsActions,
) {
    val spacing = FloveTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
        when (item.kind) {
            QuestionKind.Guess, QuestionKind.PickOne -> {
                item.options.forEachIndexed { index, option ->
                    OptionRow(option, drafts.choices[item.itemId] == index, { actions.onChoice(item.itemId, index) })
                }
            }

            QuestionKind.YesNo -> {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
                    OptionRow(
                        stringResource(R.string.question_yes),
                        drafts.choices[item.itemId] == 0,
                        { actions.onChoice(item.itemId, 0) },
                        Modifier.weight(1f),
                    )
                    OptionRow(
                        stringResource(R.string.question_no),
                        drafts.choices[item.itemId] == 1,
                        { actions.onChoice(item.itemId, 1) },
                        Modifier.weight(1f),
                    )
                }
            }

            QuestionKind.Write -> {
                // M15: the text lives in the field (saved across process death) and is handed to the
                // view model as it changes, so typing never round-trips through a StateFlow.
                var text by rememberSaveable(item.itemId) { mutableStateOf(drafts.texts[item.itemId].orEmpty()) }
                LaunchedEffect(item.itemId) {
                    if (text !=
                        drafts.texts[item.itemId].orEmpty()
                    ) {
                        actions.onText(item.itemId, text)
                    }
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
        }
        if (error != null) {
            Text(questionErrorText(error, partnerName), style = FloveTheme.type.small, color = FloveTheme.colors.error)
        }
        FloveButton(
            text = stringResource(R.string.question_submit),
            onClick = { actions.onSubmit(item) },
            modifier = Modifier.fillMaxWidth().padding(top = spacing.s2),
            enabled = drafts.canSubmit(item),
            loading = submitting,
        )
    }
}

private const val MAX_ANSWER_LENGTH = 1000

@Composable
fun QuestionsRoute(
    onBack: () -> Unit,
    onOpenReveal: (String) -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: QuestionsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions =
        androidx.compose.runtime.remember(viewModel, onBack, onOpenReveal, onOpenHistory) {
            QuestionsActions(
                onBack = onBack,
                onRetry = viewModel::refresh,
                onExpand = viewModel::onExpand,
                onChoice = viewModel::onChoice,
                onText = viewModel::onText,
                onSubmit = viewModel::onSubmit,
                onOpenReveal = onOpenReveal,
                onOpenHistory = onOpenHistory,
            )
        }
    QuestionsContent(state, actions, modifier)
}
