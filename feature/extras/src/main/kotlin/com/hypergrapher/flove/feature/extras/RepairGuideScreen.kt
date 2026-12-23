package com.hypergrapher.flove.feature.extras

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.ExtrasRepository
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.games.ArtBackground
import com.hypergrapher.flove.core.designsystem.games.BreathingCircle
import com.hypergrapher.flove.core.designsystem.games.GuideStep
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.RevealDots
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.model.games.RepairStep
import com.hypergrapher.flove.core.ui.games.GameFrame
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.collections.List

data class RepairUiState(
    val steps: List<RepairStep>? = null,
    val pauseWord: String? = null,
    val failed: Boolean = false,
)

/** The repair guide only reads: that it was opened is stored nowhere. */
@HiltViewModel
class RepairGuideViewModel
    @Inject
    constructor(
        private val extras: ExtrasRepository,
    ) : ViewModel() {
        private val failed = MutableStateFlow(false)

        val state: StateFlow<RepairUiState> =
            combine(extras.state, failed) { stored, f ->
                val steps = stored?.steps?.takeIf { it.isNotEmpty() }
                RepairUiState(steps, stored?.pauseWord, f && steps == null)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), RepairUiState())

        suspend fun whileOnScreen() = onRetry()

        fun onRetry() {
            viewModelScope.launch {
                failed.value = false
                failed.value = extras.refresh() is Outcome.Failure
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }

@Composable
internal fun RepairGuideRoute(
    routes: ExtrasRoutes,
    viewModel: RepairGuideViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    WhileOnScreen(viewModel) { viewModel.whileOnScreen() }
    RepairGuideContent(state, routes.onBack, viewModel::onRetry)
}

/** Five calm steps after a rough moment (docs/design/13-explore-games.md §9). */
@Composable
internal fun RepairGuideContent(
    state: RepairUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    startAt: Int = 0,
    phase: Float? = null,
) = Box(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
    val steps = state.steps
    if (steps == null) {
        WithoutContent(stringResource(R.string.repair_title), state.failed, onRetry, onBack)
        return@Box
    }
    val pager = rememberPagerState(startAt) { steps.size }
    val scope = rememberCoroutineScope()
    val animate = rememberAnimationsEnabled()
    val go: (Int) -> Unit = { page ->
        scope.launch { if (animate) pager.animateScrollToPage(page) else pager.scrollToPage(page) }
    }
    ArtBackground("repair", FloveTheme.colors.indigo, Modifier.matchParentSize())
    GameFrame(
        stringResource(R.string.repair_title),
        stringResource(R.string.repair_subtitle),
        onBack,
        overArt = true,
        footer = { StepButtons(pager.currentPage, steps.size, go, onBack) },
    ) {
        BreathingCircle(
            stringResource(R.string.repair_in),
            stringResource(R.string.repair_out),
            stringResource(R.string.repair_still),
            Modifier.align(Alignment.CenterHorizontally),
            size = FloveTheme.sizes.sceneEmpty,
            phase = phase,
        )
        Text(
            stringResource(R.string.repair_follow),
            Modifier.fillMaxWidth(),
            style = FloveTheme.type.small,
            color = FloveTheme.colors.text2,
            textAlign = TextAlign.Center,
        )
        HorizontalPager(
            pager,
            pageSpacing = FloveTheme.spacing.s3,
            // every page as high as the highest, so nothing jumps while swiping
            beyondViewportPageCount = steps.size,
            verticalAlignment = Alignment.Top,
        ) { i ->
            val step = steps[i]
            GuideStep(
                stringResource(R.string.repair_step, i + 1, steps.size, step.name),
                optionIcon(step.icon),
                step.title,
                step.text,
                stringResource(R.string.repair_words),
                step.words,
            )
        }
        state.pauseWord?.let { word ->
            KindNote(
                buildAnnotatedString {
                    withStyle(SpanStyle(FloveTheme.colors.text, fontWeight = FloveTheme.type.label.fontWeight)) {
                        append(stringResource(R.string.repair_pause_word, word))
                    }
                    append("\n")
                    append(stringResource(R.string.repair_pause_word_text))
                },
                FloveIcons.CirclePause,
                tint = FloveTheme.colors.indigo,
            )
        }
        KindNote(AnnotatedString(stringResource(R.string.repair_counsellor)), FloveIcons.HandHeart)
    }
}

/** The dots, and the same way by button as by swiping. */
@Composable
private fun StepButtons(
    current: Int,
    total: Int,
    go: (Int) -> Unit,
    onDone: () -> Unit,
) {
    val last = current == total - 1
    RevealDots(
        current,
        List(total) { null },
        FloveTheme.colors.indigo,
        stringResource(R.string.repair_cd_step, current + 1, total),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        if (current > 0) {
            FloveButton(
                stringResource(R.string.repair_back),
                { go(current - 1) },
                Modifier.weight(1f),
                variant = FloveButtonVariant.Ghost,
            )
        }
        FloveButton(
            stringResource(if (last) R.string.repair_done else R.string.repair_next),
            { if (last) onDone() else go(current + 1) },
            Modifier.weight(1f),
            variant = if (last) FloveButtonVariant.Primary else FloveButtonVariant.Tonal,
        )
    }
}
