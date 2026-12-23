package com.hypergrapher.flove.feature.questions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.DateDivider
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SkeletonBox
import com.hypergrapher.flove.core.designsystem.TonePill
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.designsystem.isScrolledPastTopBarThreshold
import com.hypergrapher.flove.core.model.HistoryAnswer
import com.hypergrapher.flove.core.model.HistoryItem
import com.hypergrapher.flove.core.model.QuestionKind
import com.hypergrapher.flove.core.model.withPartner
import com.hypergrapher.flove.core.premium.PremiumFeature
import com.hypergrapher.flove.core.premium.PremiumGate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.hypergrapher.flove.core.designsystem.R as DesignR

class QuestionHistoryActions(
    val onBack: () -> Unit = {},
    val onOpenPremium: (PremiumFeature) -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/** Past days of questions that both of us answered, newest first. Premium; free couples see the teaser (M06). */
@Composable
fun QuestionHistoryContent(
    state: QuestionHistoryUiState,
    actions: QuestionHistoryActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val scroll = rememberScrollState()
    Column(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        FloveTopBar(
            title = stringResource(R.string.history_title),
            scrolled = scroll.isScrolledPastTopBarThreshold(),
            onBack = actions.onBack,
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
            PremiumGate(
                state = state.premium,
                feature = PremiumFeature.QuestionHistory,
                onOpenPremium = actions.onOpenPremium,
                modifier = Modifier.padding(top = spacing.s3),
            ) {
                HistoryBody(state, actions)
            }
        }
    }
}

@Composable
private fun HistoryBody(
    state: QuestionHistoryUiState,
    actions: QuestionHistoryActions,
) {
    val spacing = FloveTheme.spacing
    val dateFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL) }
    when {
        state.loading -> {
            HistoryLoading(stringResource(R.string.history_loading))
        }

        state.error != null && state.days.isEmpty() -> {
            EmptyState(
                title = stringResource(R.string.history_load_failed),
                body = stringResource(loadErrorText(state.error)),
                image = { SceneArt(Scene.Cloud, size = FloveTheme.sizes.sceneEmpty) },
                action = {
                    FloveButton(
                        text = stringResource(R.string.questions_retry),
                        onClick = actions.onRetry,
                        variant = FloveButtonVariant.Tonal,
                    )
                },
            )
        }

        state.days.isEmpty() -> {
            EmptyState(
                title = stringResource(R.string.history_empty_title),
                body = stringResource(R.string.history_empty_body),
                image = { SceneArt(Scene.Questions, size = FloveTheme.sizes.sceneEmpty) },
            )
        }

        else -> {
            state.days.forEach { day ->
                DateDivider(day.day.format(dateFormat), Modifier.padding(top = spacing.s3))
                day.items.forEach { item -> HistoryCard(item, state.partnerName) }
            }
            if (state.canLoadMore) {
                FloveButton(
                    text = stringResource(R.string.history_load_more),
                    onClick = actions.onLoadMore,
                    modifier = Modifier.fillMaxWidth(),
                    variant = FloveButtonVariant.Tonal,
                    loading = state.loadingMore,
                )
            }
        }
    }
}

/** The shape of this page while it loads: a date line and two short cards (review M19 L8). */
@Composable
private fun HistoryLoading(label: String) {
    val spacing = FloveTheme.spacing
    Column(
        Modifier.padding(top = spacing.s3).semantics(mergeDescendants = true) { contentDescription = label },
        verticalArrangement = Arrangement.spacedBy(spacing.s3),
    ) {
        SkeletonBox(
            Modifier.width(spacing.s10 * DATE_LINE_WIDE).height(spacing.s5),
            RoundedCornerShape(FloveTheme.radii.md),
        )
        val shape = RoundedCornerShape(FloveTheme.radii.xl)
        repeat(2) { SkeletonBox(Modifier.fillMaxWidth().height(FloveTheme.sizes.deckCard), shape) }
    }
}

/** The loading date line is this many of the widest space. */
private const val DATE_LINE_WIDE = 3

@Composable
private fun HistoryCard(
    item: HistoryItem,
    partnerName: String,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val matched = item.kind.isChoice && item.mine.choice != null && item.mine.choice == item.theirs.choice
    FloveCard(Modifier.fillMaxWidth(), accent = item.kind.color) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.s2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TonePill(kindLabel(item.kind), item.kind.icon, item.kind.color)
                if (matched) FlovePill(stringResource(R.string.reveal_matched), tone = FlovePillTone.Mint)
            }
            Text(item.prompt.withPartner(partnerName), style = FloveTheme.type.label, color = colors.text)
            AnswerLine(stringResource(R.string.history_you), item, item.mine, colors.violetText)
            AnswerLine(partnerName, item, item.theirs, colors.roseText)
        }
    }
}

@Composable
private fun AnswerLine(
    who: String,
    item: HistoryItem,
    answer: HistoryAnswer,
    tone: Color,
) {
    val colors = FloveTheme.colors
    val text =
        when (item.kind) {
            QuestionKind.Write -> answer.text.orEmpty()
            QuestionKind.YesNo -> stringResource(if (answer.choice == 0) R.string.reveal_yes else R.string.reveal_no)
            else -> item.options.getOrNull(answer.choice ?: -1).orEmpty()
        }
    Column {
        Text(who, style = FloveTheme.type.caption, color = tone)
        Text(text, style = FloveTheme.type.body, color = colors.text)
    }
}

@Composable
fun QuestionHistoryRoute(
    onBack: () -> Unit,
    onOpenPremium: (PremiumFeature) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: QuestionHistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions =
        remember(viewModel, onBack, onOpenPremium) {
            QuestionHistoryActions(
                onBack = onBack,
                onOpenPremium = onOpenPremium,
                onLoadMore = viewModel::loadMore,
                onRetry = viewModel::refresh,
            )
        }
    QuestionHistoryContent(state, actions, modifier)
}
