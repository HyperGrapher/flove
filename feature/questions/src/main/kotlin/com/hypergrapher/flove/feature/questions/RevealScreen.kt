package com.hypergrapher.flove.feature.questions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveBrushes
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.HeartBurst
import com.hypergrapher.flove.core.designsystem.HeartFilled
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.ThreadBubble
import com.hypergrapher.flove.core.designsystem.TonePill
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.designsystem.isScrolledPastTopBarThreshold
import com.hypergrapher.flove.core.designsystem.scene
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
    // Review M19 M4: the page opens at the verdict and the answers; only a message that arrives later scrolls to it.
    var seen by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(state.openedWith, state.messages.size) {
        val known = maxOf(seen, state.openedWith ?: return@LaunchedEffect)
        seen = maxOf(known, state.messages.size)
        if (state.messages.size > known) {
            // the new bubble is laid out first, so the end is the new end
            withFrameNanos {}
            scroll.animateScrollTo(scroll.maxValue)
        }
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
                    Verdict(state, item)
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

/** The question again, turned over: its kind's colour, the scene, and whether we said the same. */
@Composable
private fun Verdict(
    state: RevealUiState,
    item: DailyItem,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val matched = state.matched == true
    val tone = if (matched) colors.mint else item.kind.color
    FloveCard(Modifier.fillMaxWidth().cardIn(0), variant = FloveCardVariant.Large, accent = tone, stars = true) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
            TonePill(kindLabel(item.kind), item.kind.icon, item.kind.color)
            Text(
                item.prompt.withPartner(state.partnerName),
                style = FloveTheme.type.heading,
                color = colors.text,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.s3),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.s1)) {
                    Text(
                        stringResource(if (matched) R.string.reveal_matched else R.string.reveal_now_you_know),
                        style = FloveTheme.type.title,
                        color = if (matched) colors.mint else colors.violet2,
                    )
                    if (state.theirs != null) {
                        Text(
                            stringResource(if (matched) R.string.reveal_matched_body else R.string.reveal_now_body),
                            style = FloveTheme.type.small,
                            color = colors.text2,
                        )
                    }
                }
                SceneArt(if (matched) Scene.Hearts else item.kind.scene, size = FloveTheme.sizes.sceneSmall)
            }
        }
    }
}

/** Both answers, each lit in its writer's colour, joined by a heart when they are the same. */
@Composable
private fun AnswerCards(
    state: RevealUiState,
    item: DailyItem,
) {
    val colors = FloveTheme.colors
    val gap = FloveTheme.spacing.s3
    val heart = FloveTheme.spacing.s10
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        AnswerCard(
            name = stringResource(R.string.reveal_my_answer),
            initial = state.myName,
            tone = AvatarTone.Me,
            light = colors.violet2,
            text = state.mine?.let { answerText(item, it) }.orEmpty(),
            image = state.myAvatar,
            modifier = Modifier.cardIn(1),
        )
        // review M19 L5: the heart belongs to the gap above the second card, however tall either card is
        Box {
            AnswerCard(
                name = stringResource(R.string.reveal_partner_answer, state.partnerName),
                initial = state.partnerName,
                tone = AvatarTone.Partner,
                light = colors.rose,
                text =
                    state.theirs?.let { answerText(item, it) }
                        ?: stringResource(R.string.reveal_partner_missing, state.partnerName),
                image = state.partnerAvatar,
                modifier = Modifier.cardIn(2),
            )
            if (state.matched == true) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = -(heart + gap) / 2)
                        .cardIn(MATCH_HEART)
                        .size(heart)
                        .background(FloveBrushes.love, CircleShape)
                        .border(2.dp, colors.bg, CircleShape)
                        .testTag(MATCH_HEART_TAG),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        FloveIcons.HeartFilled,
                        contentDescription = null,
                        Modifier.size(FloveTheme.spacing.s5),
                        tint = colors.onAccent,
                    )
                }
            }
        }
    }
}

internal const val MATCH_HEART_TAG = "match-heart"

/** The heart lands after both cards. */
private const val MATCH_HEART = 6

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
    light: Color,
    text: String,
    image: com.hypergrapher.flove.core.model.AvatarLink?,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    FloveCard(modifier.fillMaxWidth(), accent = light, edge = true) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                Avatar(initial, size = AvatarSize.Sm, tone = tone, image = image.toAvatarImage())
                Text(name, style = FloveTheme.type.small, color = colors.text2)
            }
            Text(text, style = FloveTheme.type.section, color = colors.text)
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
