package com.hypergrapher.flove.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTabBarDefaults
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveToastHost
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SkeletonBox
import com.hypergrapher.flove.core.designsystem.headerGlow
import com.hypergrapher.flove.core.designsystem.rememberFloveToastState
import com.hypergrapher.flove.core.model.games.ExploreState
import com.hypergrapher.flove.core.model.games.GameDeck
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.ui.games.ComfortSheet
import com.hypergrapher.flove.core.ui.games.GamePremiumSheet
import com.hypergrapher.flove.core.ui.games.partner

/** What the games ask the app to open. */
data class ExploreRoutes(
    val onRound: (roundId: String) -> Unit = {},
    val onIntro: (deck: String, live: Boolean) -> Unit = { _, _ -> },
    val onType: (GameType) -> Unit = {},
    val onHistory: (GameType?) -> Unit = {},
    val onPremium: () -> Unit = {},
    val onLearned: () -> Unit = {},
    /** Plans a wish we share. */
    val onPlan: (title: String) -> Unit = {},
    val onCheckIn: () -> Unit = {},
    val onCup: () -> Unit = {},
    val onDates: () -> Unit = {},
    val onBucketList: () -> Unit = {},
    val onRepair: () -> Unit = {},
    val onHum: () -> Unit = {},
    val onClips: () -> Unit = {},
    val onWho: () -> Unit = {},
)

/** The taps on Explore and the type page. */
data class ExploreActions(
    val onComfort: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onPlayLive: () -> Unit = {},
    val onDeck: (GameDeck) -> Unit = {},
    val onPrompts: (GameDeck) -> Unit = {},
    val onUnlock: (GameDeck) -> Unit = {},
    val onStart: (GameDeck) -> Unit = {},
)

@Composable
internal fun ExploreRoute(
    routes: ExploreRoutes,
    modifier: Modifier = Modifier,
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ExploreEffects(viewModel, routes)
    Box(modifier.fillMaxSize()) {
        ExploreContent(
            state,
            routes,
            ExploreActions(
                onComfort = viewModel::onComfort,
                onRetry = viewModel::onRetry,
                onPlayLive = viewModel::onPlayLive,
                onDeck = viewModel::onDeck,
                onStart = { viewModel.onStart(it) },
            ),
        )
        ExploreOverlays(state, viewModel, routes)
    }
}

/** I am in the games' room while the screen is on, and a started round opens. */
@Composable
internal fun ExploreEffects(
    viewModel: ExploreViewModel,
    routes: ExploreRoutes,
) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.whileOnScreen() }
    }
    LaunchedEffect(viewModel) {
        viewModel.nav.collect {
            when (it) {
                is ExploreNav.Round -> routes.onRound(it.roundId)
                is ExploreNav.Intro -> routes.onIntro(it.deck, it.live)
            }
        }
    }
}

/** The sheets and the toast shared by Explore and the type page. */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.ExploreOverlays(
    state: ExploreUiState,
    viewModel: ExploreViewModel,
    routes: ExploreRoutes,
    introFirst: Boolean = false,
) {
    val sheet = state.sheet
    if (sheet != null) {
        FloveBottomSheet(viewModel::onCloseSheet) {
            when (sheet) {
                ExploreSheet.Comfort -> {
                    ComfortSheet(
                        mine = state.explore?.myComfort ?: 2,
                        shared = state.explore?.comfort ?: 2,
                        partner = state.people.partner,
                        failed = state.comfortFailed,
                        onPick = viewModel::onPickComfort,
                        onDone = viewModel::onCloseSheet,
                    )
                }

                is ExploreSheet.Deck -> {
                    DeckSheet(
                        sheet,
                        state,
                        onStart = { viewModel.onStart(sheet.deck, introFirst) },
                        onRetry = { viewModel.onPrompts(sheet.deck) },
                        onUnlock = { viewModel.onUnlock(sheet.deck) },
                        onComfort = viewModel::onComfort,
                    )
                }

                is ExploreSheet.Premium -> {
                    GamePremiumSheet(
                        sheet.deck,
                        onSeePremium = {
                            viewModel.onCloseSheet()
                            routes.onPremium()
                        },
                        onNotNow = viewModel::onCloseSheet,
                    )
                }
            }
        }
    }
    NoticeToast(state.notice, viewModel::onNoticeShown)
}

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.NoticeToast(
    notice: ExploreNotice?,
    onShown: () -> Unit,
) {
    val toast = rememberFloveToastState()
    val text =
        when (notice) {
            ExploreNotice.Offline -> stringResource(R.string.explore_notice_offline)
            ExploreNotice.OfflineChange -> stringResource(R.string.explore_notice_offline_change)
            ExploreNotice.DeckEmpty -> stringResource(R.string.explore_notice_empty)
            ExploreNotice.Failed -> stringResource(R.string.explore_notice_failed)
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

@Composable
fun ExploreContent(
    state: ExploreUiState,
    routes: ExploreRoutes,
    actions: ExploreActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(FloveTheme.colors.bg)
            .verticalScroll(rememberScrollState())
            .headerGlow(FloveTheme.colors.indigo, FloveTheme.colors.peach)
            .statusBarsPadding()
            .padding(bottom = FloveTabBarDefaults.contentBottomPadding),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s5),
    ) {
        ExploreHeader(actions.onComfort, { routes.onHistory(null) })
        val explore = state.explore
        when {
            explore != null -> Loaded(explore, state, routes, actions)
            state.failed -> LoadingFailed(actions.onRetry)
            else -> Loading()
        }
    }
}

@Composable
private fun Loaded(
    explore: ExploreState,
    state: ExploreUiState,
    routes: ExploreRoutes,
    actions: ExploreActions,
) {
    val screen = Modifier.padding(horizontal = FloveTheme.spacing.screen)
    state.partnerHere?.let { PartnerHere(it, explore, state, actions.onPlayLive, screen) }
    // a round that waits goes first, then the check-in, then something new (docs/design/13-explore-games.md §5)
    if (state.checkInFirst) {
        CheckInTile(
            state,
            routes,
            screen,
        )
    } else {
        YourMoveCard(explore, state, routes, actions, screen)
    }
    InPlayRail(explore, state.people, routes)
    TypesSection(explore, routes)
    DecksSection(explore, actions, screen)
    StorySection(explore, routes, screen)
    LatelySection(explore, state, routes, screen)
    BeyondSection(state, routes, screen)
}

@Composable
private fun ExploreHeader(
    onComfort: () -> Unit,
    onHistory: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = FloveTheme.spacing.screen)
            .padding(top = FloveTheme.spacing.s5),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.explore_title),
                Modifier.semantics { heading() },
                style = FloveTheme.type.gameTitle,
                color = FloveTheme.colors.text,
            )
            Text(
                stringResource(R.string.explore_subtitle),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.text2,
            )
        }
        FloveIconButton(FloveIcons.History, stringResource(R.string.explore_cd_history), onHistory, filled = true)
        FloveIconButton(
            FloveIcons.SlidersHorizontal,
            stringResource(R.string.explore_cd_comfort),
            onComfort,
            filled = true,
        )
    }
}

@Composable
private fun Loading() {
    Column(
        Modifier.padding(horizontal = FloveTheme.spacing.screen),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s5),
    ) {
        SkeletonBox(Modifier.fillMaxWidth().height(FloveTheme.sizes.onThisDayHeight))
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
                repeat(2) { SkeletonBox(Modifier.weight(1f).height(FloveTheme.sizes.letterEnvelope)) }
            }
        }
    }
}

@Composable
private fun LoadingFailed(onRetry: () -> Unit) {
    EmptyState(
        stringResource(R.string.explore_loading_failed),
        stringResource(R.string.explore_loading_failed_text),
        image = { SceneArt(Scene.Cloud, size = FloveTheme.sizes.sceneEmpty) },
        action = { FloveButton(stringResource(R.string.explore_retry), onRetry) },
    )
}
