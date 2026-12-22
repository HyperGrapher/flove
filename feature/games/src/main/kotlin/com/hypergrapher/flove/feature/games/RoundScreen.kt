package com.hypergrapher.flove.feature.games

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveToastHost
import com.hypergrapher.flove.core.designsystem.SkeletonBox
import com.hypergrapher.flove.core.designsystem.games.GameTopBar
import com.hypergrapher.flove.core.designsystem.rememberFloveToastState

@Composable
internal fun RoundRoute(
    roundId: String,
    promptId: String?,
    routes: RoundRoutes,
    modifier: Modifier = Modifier,
) {
    val viewModel =
        hiltViewModel<RoundViewModel, RoundViewModel.Factory>(key = "round-$roundId") { it.create(roundId, promptId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.whileOnScreen() }
    }
    LaunchedEffect(viewModel) {
        viewModel.nav.collect {
            when (it) {
                RoundNav.Close -> routes.onClose()
                is RoundNav.Round -> routes.onRound(it.roundId)
            }
        }
    }
    val playing =
        state.page is RoundPage.Play || state.page == RoundPage.Ready || state.page is RoundPage.Card ||
            state.page is RoundPage.CheckUp
    val close = { if (playing) viewModel.onSheet(RoundSheet.Close()) else routes.onClose() }
    // Back goes one card back; at the first one it offers to leave.
    BackHandler(enabled = playing) { if (!viewModel.onBackStep()) close() }
    Box(modifier.fillMaxSize()) {
        RoundContent(state, actions(viewModel, routes, close, state))
        RoundSheets(state, viewModel, routes)
        RoundToast(state.notice, viewModel::onNoticeShown)
    }
}

private fun actions(
    viewModel: RoundViewModel,
    routes: RoundRoutes,
    close: () -> Unit,
    state: RoundUiState,
) = RoundActions(
    onClose = close,
    onLeave = routes.onClose,
    onRetry = viewModel::onRetry,
    onSheet = viewModel::onSheet,
    onAnswer = viewModel::onAnswer,
    onRank = viewModel::onRank,
    onRate = viewModel::onRate,
    onPassRest = viewModel::onPassRest,
    onStage = viewModel::onStage,
    onDraft = viewModel::onDraft,
    onShare = viewModel::onShare,
    onNext = viewModel::onNext,
    onPass = viewModel::onPass,
    onBack = { viewModel.onBackStep() },
    onFinish = viewModel::onFinish,
    onNudge = viewModel::onNudge,
    onFlip = viewModel::onFlip,
    onNextCard = viewModel::onNextCard,
    onSkip = viewModel::onSkipToResults,
    onReact = viewModel::onReact,
    onThread = viewModel::onThread,
    onKeepPrivate = viewModel::onKeepPrivate,
    onPlayAgain = viewModel::onPlayAgain,
    onHistory = { routes.onHistory(state.type) },
    onPlanCall = routes.onPlanCall,
    onPlanWish = routes.onPlan,
    onPremium = { viewModel.onSheet(RoundSheet.Premium(null)) },
    onPauseWord = viewModel::onPauseWord,
)

@Composable
internal fun BoxScope.RoundToast(
    notice: RoundNotice?,
    onShown: () -> Unit,
) {
    val toast = rememberFloveToastState()
    val text =
        when (notice) {
            RoundNotice.Offline -> stringResource(R.string.round_n_offline)
            RoundNotice.Failed -> stringResource(R.string.round_n_failed)
            RoundNotice.Nudged -> stringResource(R.string.round_n_nudged)
            RoundNotice.NudgedToday -> stringResource(R.string.round_nudged)
            RoundNotice.DeckEmpty -> stringResource(R.string.round_n_deck_empty)
            RoundNotice.CardWasOpen -> stringResource(R.string.round_n_card_open)
            RoundNotice.AnswersMissing -> stringResource(R.string.round_n_missing)
            RoundNotice.AnswerNotSaved -> stringResource(R.string.round_n_not_saved)
            null -> ""
        }
    LaunchedEffect(notice) {
        if (notice != null) {
            toast.show(text)
            onShown()
        }
    }
    FloveToastHost(toast)
}

/** Which of the pages a round is on; the change between two of them is a short cross-fade. */
@Composable
internal fun RoundContent(
    state: RoundUiState,
    actions: RoundActions,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        state.page,
        modifier.fillMaxSize().background(FloveTheme.colors.bg),
        transitionSpec = { fadeIn(tween(FloveMotion.MEDIUM)) togetherWith fadeOut(tween(FloveMotion.MEDIUM / 2)) },
        contentKey = { if (it is RoundPage.CheckUp) it else it::class },
        label = "round",
    ) { page ->
        val round = state.round
        val type = state.type
        if (round == null || type == null) {
            WithoutRound(page, actions)
            return@AnimatedContent
        }
        when (page) {
            is RoundPage.Play -> {
                PlayPage(page, round, type, state, actions)
            }

            is RoundPage.CheckUp -> {
                CheckUpPage(page.stage, round, state, actions)
            }

            RoundPage.Together -> {
                if (round.card.checkUp) {
                    GrowthPage(round, state, actions)
                } else {
                    SharedWishesPage(round, state, actions)
                }
            }

            RoundPage.Ready -> {
                if (round.card.live) {
                    WaitingPage(
                        round,
                        type,
                        state,
                        actions,
                    )
                } else {
                    ReadyPage(round, type, state, actions)
                }
            }

            is RoundPage.Card -> {
                CardPage(page, round, type, state, actions)
            }

            RoundPage.Waiting -> {
                WaitingPage(round, type, state, actions)
            }

            is RoundPage.Reveal -> {
                RevealPage(page, round, type, state, actions)
            }

            is RoundPage.Results -> {
                ResultsPage(page, round, type, state, actions)
            }

            else -> {
                WithoutRound(page, actions)
            }
        }
    }
}

@Composable
private fun WithoutRound(
    page: RoundPage,
    actions: RoundActions,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        GameTopBar("", "", stringResource(R.string.round_cd_close), actions.onLeave)
        when (page) {
            RoundPage.Failed -> {
                EmptyState(
                    stringResource(R.string.round_failed),
                    stringResource(R.string.round_failed_text),
                    action = { FloveButton(stringResource(R.string.round_retry), actions.onRetry) },
                )
            }

            RoundPage.Gone, RoundPage.Ended -> {
                EmptyState(
                    stringResource(if (page == RoundPage.Gone) R.string.round_gone else R.string.round_ended),
                    stringResource(R.string.round_ended_text),
                    action = { FloveButton(stringResource(R.string.round_leave), actions.onLeave) },
                )
            }

            RoundPage.Locked -> {
                EmptyState(
                    stringResource(R.string.round_locked),
                    stringResource(R.string.round_locked_text),
                    action = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
                        ) {
                            FloveButton(stringResource(R.string.round_see_premium), actions.onPremium)
                            FloveButton(
                                stringResource(R.string.round_leave),
                                actions.onLeave,
                                variant = FloveButtonVariant.Ghost,
                            )
                        }
                    },
                )
            }

            else -> {
                SkeletonBox(Modifier.padding(FloveTheme.spacing.screen).fillMaxWidth().weight(1f))
            }
        }
    }
}

/**
 * The frame of play, waiting and reveal: the bar, what scrolls, and the footer that stays above the keyboard.
 * [centered] puts short content in the middle of a tall phone.
 */
@Composable
internal fun RoundFrame(
    title: String,
    subtitle: String,
    actions: RoundActions,
    footer: @Composable ColumnScope.() -> Unit,
    centered: Boolean = false,
    top: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GameTopBar(
            title,
            subtitle,
            stringResource(R.string.round_cd_close),
            actions.onClose,
            comfortLabel = stringResource(R.string.round_cd_comfort),
            onComfort = { actions.onSheet(RoundSheet.Comfort) },
        )
        top?.let { Column(Modifier.padding(vertical = FloveTheme.spacing.s2), content = it) }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val room = maxHeight
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = room)
                    .padding(horizontal = FloveTheme.spacing.screen)
                    .padding(top = FloveTheme.spacing.s2, bottom = FloveTheme.spacing.s5),
                verticalArrangement =
                    Arrangement.spacedBy(
                        FloveTheme.spacing.s3,
                        if (centered) Alignment.CenterVertically else Alignment.Top,
                    ),
                content = content,
            )
            // what scrolls on goes under a short fade, not into a hard cut (review M14 L10)
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(FloveTheme.spacing.s5)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, FloveTheme.colors.bg))),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = FloveTheme.spacing.screen)
                .padding(top = FloveTheme.spacing.s2, bottom = FloveTheme.spacing.s4),
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
            content = footer,
        )
    }
}

/** The close button that floats over a page with a hero; solid, so content can scroll under it. */
@Composable
internal fun FloatingClose(onClose: () -> Unit) =
    FloveIconButton(
        FloveIcons.X,
        stringResource(R.string.round_cd_close),
        onClose,
        Modifier
            .statusBarsPadding()
            .padding(FloveTheme.spacing.s2)
            .background(FloveTheme.colors.surface, CircleShape),
        filled = true,
    )
