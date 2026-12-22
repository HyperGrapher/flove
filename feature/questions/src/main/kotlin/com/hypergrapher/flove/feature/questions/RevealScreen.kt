package com.hypergrapher.flove.feature.questions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.HeartBurst
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.ThreadBubble
import com.hypergrapher.flove.core.designsystem.isScrolledPastTopBarThreshold
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.model.Answer
import com.hypergrapher.flove.core.model.DailyItem
import com.hypergrapher.flove.core.model.QuestionKind
import com.hypergrapher.flove.core.model.withPartner

class RevealActions(
    val onBack: () -> Unit = {},
    val onDraft: (String) -> Unit = {},
    val onSend: () -> Unit = {},
    val onRetry: () -> Unit = {},
    /** Opens the memory editor, prefilled with the question as its title. */
    val onSaveAsMemory: (String) -> Unit = {},
    /** Opens the calendar's editor as a date, together, for this question (M13). */
    val onMakeDate: (String) -> Unit = {},
)

@Composable
fun RevealContent(
    state: RevealUiState,
    actions: RevealActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val scroll = rememberScrollState()
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) scroll.animateScrollTo(scroll.maxValue)
    }
    Box(modifier.fillMaxSize().background(FloveTheme.colors.bg).imePadding()) {
        Column(Modifier.fillMaxSize()) {
            FloveTopBar(
                title = stringResource(R.string.reveal_title),
                scrolled = scroll.isScrolledPastTopBarThreshold(),
                onBack = actions.onBack,
            )
            val item = state.item
            if (item != null) {
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(scroll)
                        .padding(horizontal = spacing.screen)
                        .navigationBarsPadding()
                        .padding(bottom = spacing.s8),
                    verticalArrangement = Arrangement.spacedBy(spacing.s3),
                ) {
                    MatchHeader(state.matched)
                    Text(
                        item.prompt.withPartner(state.partnerName),
                        style = FloveTheme.type.section,
                        color = FloveTheme.colors.text,
                    )
                    AnswerCards(state, item)
                    Thread(state, actions)
                }
            } else if (state.unavailable) {
                EmptyState(
                    title = stringResource(R.string.reveal_unavailable_title),
                    body = stringResource(R.string.reveal_unavailable_body),
                    image = { SceneArt(Scene.Questions, size = FloveTheme.sizes.sceneEmpty) },
                    action = {
                        FloveButton(stringResource(R.string.reveal_unavailable_back), onClick = actions.onBack)
                    },
                )
            } else if (state.loadFailed) {
                EmptyState(
                    title = stringResource(R.string.reveal_load_failed_title),
                    body = stringResource(R.string.reveal_load_failed_body),
                    image = { SceneArt(Scene.Cloud, size = FloveTheme.sizes.sceneEmpty) },
                    action = {
                        FloveButton(
                            stringResource(R.string.reveal_load_failed_retry),
                            onClick = actions.onRetry,
                        )
                    },
                )
            }
        }
        HeartBurst(
            trigger = state.burst,
            modifier =
                Modifier.align(Alignment.TopCenter).padding(
                    top =
                        spacing.s10 + spacing.s10,
                ),
        )
    }
}

@Composable
private fun MatchHeader(matched: Boolean?) {
    val colors = FloveTheme.colors
    val (text, tone) =
        if (matched == true) {
            stringResource(R.string.reveal_matched) to colors.mint
        } else {
            stringResource(R.string.reveal_now_you_know) to colors.violet2
        }
    Text(text, style = FloveTheme.type.title, color = tone)
}

@Composable
private fun AnswerCards(
    state: RevealUiState,
    item: DailyItem,
) {
    val colors = FloveTheme.colors
    AnswerCard(
        name = stringResource(R.string.reveal_my_answer),
        initial = state.myName,
        tone = AvatarTone.Me,
        edge = colors.violet2,
        text = state.mine?.let { answerText(item, it) }.orEmpty(),
        image = state.myAvatar,
    )
    AnswerCard(
        name = stringResource(R.string.reveal_partner_answer, state.partnerName),
        initial = state.partnerName,
        tone = AvatarTone.Partner,
        edge = colors.rose,
        text =
            state.theirs?.let { answerText(item, it) }
                ?: stringResource(R.string.reveal_partner_missing, state.partnerName),
        image = state.partnerAvatar,
    )
}

@Composable
private fun answerText(
    item: DailyItem,
    answer: Answer,
): String =
    when (item.kind) {
        QuestionKind.Write -> answer.text.orEmpty()
        QuestionKind.YesNo -> stringResource(if (answer.choice == 0) R.string.reveal_yes else R.string.reveal_no)
        else -> item.options.getOrNull(answer.choice ?: -1).orEmpty()
    }

@Composable
private fun AnswerCard(
    name: String,
    initial: String,
    tone: AvatarTone,
    edge: Color,
    text: String,
    image: com.hypergrapher.flove.core.model.AvatarLink?,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card),
    ) {
        Box(Modifier.width(spacing.s1).fillMaxHeight().background(edge))
        Column(Modifier.padding(spacing.s4), verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                Avatar(initial, size = AvatarSize.Xs, tone = tone, image = image.toAvatarImage())
                Text(name, style = FloveTheme.type.caption, color = colors.text2)
            }
            Text(text, style = FloveTheme.type.body, color = colors.text)
        }
    }
}

@Composable
private fun Thread(
    state: RevealUiState,
    actions: RevealActions,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    Text(
        stringResource(R.string.reveal_thread_title),
        style = FloveTheme.type.section,
        color = colors.text,
        modifier = Modifier.padding(top = spacing.s3),
    )
    if (state.messages.isEmpty()) {
        Text(stringResource(R.string.reveal_thread_empty), style = FloveTheme.type.small, color = colors.text3)
    }
    state.messages.forEach { ThreadBubble(it.body, mine = it.authorId == state.myId) }
    state.item?.let { item ->
        // Wraps as a whole button on a narrow screen instead of breaking a label (L14).
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.s2),
            verticalArrangement = Arrangement.spacedBy(spacing.s2),
        ) {
            FloveButton(
                text = stringResource(R.string.reveal_save_as_memory),
                onClick = { actions.onSaveAsMemory(item.prompt.withPartner(state.partnerName)) },
                variant = FloveButtonVariant.Tonal,
                size = FloveButtonSize.Small,
                leadingIcon = FloveIcons.Bookmark,
            )
            FloveButton(
                text = stringResource(R.string.reveal_make_date),
                onClick = { actions.onMakeDate(item.prompt.withPartner(state.partnerName)) },
                variant = FloveButtonVariant.Tonal,
                size = FloveButtonSize.Small,
                leadingIcon = FloveIcons.CalendarPlus,
            )
        }
    }
    FloveTextField(
        value = state.draft,
        onValueChange = actions.onDraft,
        label = stringResource(R.string.reveal_thread_hint),
    )
    if (state.sendError != null) {
        Text(stringResource(R.string.reveal_thread_error), style = FloveTheme.type.small, color = colors.error)
    }
    FloveButton(
        text = stringResource(R.string.reveal_thread_send),
        onClick = actions.onSend,
        modifier = Modifier.fillMaxWidth(),
        size = FloveButtonSize.Small,
        leadingIcon = FloveIcons.Send,
        enabled = state.draft.isNotBlank(),
        loading = state.sending,
    )
}

@Composable
fun RevealRoute(
    itemId: String,
    onBack: () -> Unit,
    onSaveAsMemory: (String) -> Unit,
    onMakeDate: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: RevealViewModel =
        hiltViewModel<RevealViewModel, RevealViewModel.Factory>(key = itemId) { factory -> factory.create(itemId) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.setVisible(true)
        onStopOrDispose { viewModel.setVisible(false) }
    }
    val actions =
        remember(viewModel, onBack, onSaveAsMemory, onMakeDate) {
            RevealActions(
                onBack = onBack,
                onDraft = viewModel::onDraft,
                onSend = viewModel::onSend,
                onRetry = viewModel::retry,
                onSaveAsMemory = onSaveAsMemory,
                onMakeDate = onMakeDate,
            )
        }
    RevealContent(state, actions, modifier)
}
