package com.hypergrapher.flove.feature.questions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SkeletonBox
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.isScrolledPastTopBarThreshold
import com.hypergrapher.flove.core.model.DailyItem
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.hypergrapher.flove.core.designsystem.R as DesignR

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

                state.loadError != null -> {
                    LoadFailed(state.loadError, actions.onRetry)
                }

                else -> {
                    Loading(stringResource(R.string.questions_loading))
                }
            }
        }
    }
}

private const val SECONDS_PER_MINUTE = 60

@Composable
private fun LoadFailed(
    error: FloveError,
    onRetry: () -> Unit,
) {
    EmptyState(
        title = stringResource(R.string.questions_load_failed),
        body = stringResource(loadErrorText(error)),
        image = { SceneArt(Scene.Cloud, size = FloveTheme.sizes.sceneEmpty) },
        action = {
            FloveButton(stringResource(R.string.questions_retry), onRetry, variant = FloveButtonVariant.Tonal)
        },
    )
}

/** Only a missing connection is blamed on the connection (review M19 L7). */
internal fun loadErrorText(error: FloveError): Int =
    if (error == FloveError.Network) DesignR.string.error_network else DesignR.string.error_generic

/** The shape of the page while it loads: the hero, then cards. [label] is what a screen reader says. */
@Composable
internal fun Loading(label: String) {
    Column(
        Modifier.semantics(mergeDescendants = true) { contentDescription = label },
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        val shape = RoundedCornerShape(FloveTheme.radii.xl)
        SkeletonBox(Modifier.fillMaxWidth().height(FloveTheme.sizes.deckHero), shape)
        repeat(2) { SkeletonBox(Modifier.fillMaxWidth().height(FloveTheme.sizes.deckCard), shape) }
    }
}

@Composable
private fun QuestionList(
    state: QuestionsUiState,
    actions: QuestionsActions,
) {
    val set = state.set ?: return
    QuestionsHero(state)
    set.items.forEachIndexed { index, item ->
        QuestionCard(
            item = item,
            state = state,
            actions = actions,
            modifier = Modifier.cardIn(index + 1),
        )
    }
}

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
