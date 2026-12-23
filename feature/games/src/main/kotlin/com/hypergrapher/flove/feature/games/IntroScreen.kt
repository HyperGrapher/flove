package com.hypergrapher.flove.feature.games

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SkeletonBox
import com.hypergrapher.flove.core.designsystem.games.GameHero
import com.hypergrapher.flove.core.designsystem.games.HeroPill
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.LiveDot
import com.hypergrapher.flove.core.designsystem.games.ModeCard
import com.hypergrapher.flove.core.designsystem.games.NotedHeader
import com.hypergrapher.flove.core.designsystem.games.StepList
import com.hypergrapher.flove.core.designsystem.games.color
import com.hypergrapher.flove.core.model.games.ExploreRules
import com.hypergrapher.flove.core.model.games.GameDeck
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.ui.games.ComfortSheet
import com.hypergrapher.flove.core.ui.games.GamePremiumSheet
import com.hypergrapher.flove.core.ui.games.depthRangeRes
import com.hypergrapher.flove.core.ui.games.depthRes
import com.hypergrapher.flove.core.ui.games.gameSteps
import com.hypergrapher.flove.core.ui.games.nameRes
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.R as UiR

@Composable
internal fun IntroRoute(
    deck: String,
    live: Boolean,
    routes: RoundRoutes,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<IntroViewModel, IntroViewModel.Factory>(key = "intro-$deck") { it.create(deck, live) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.whileOnScreen() }
    }
    LaunchedEffect(viewModel) { viewModel.nav.collect { if (it is RoundNav.Round) routes.onRound(it.roundId) } }
    Box(modifier.fillMaxSize()) {
        IntroContent(
            state,
            IntroActions(
                routes.onClose,
                viewModel::onRetry,
                viewModel::onMode,
                { viewModel.onSheet(RoundSheet.Comfort) },
                viewModel::onStart,
            ),
        )
        IntroSheets(state, viewModel, routes)
        RoundToast(state.notice, viewModel::onNoticeShown)
    }
}

@Composable
private fun IntroSheets(
    state: IntroUiState,
    viewModel: IntroViewModel,
    routes: RoundRoutes,
) {
    val sheet = state.sheet ?: return
    val close = { viewModel.onSheet(null) }
    FloveBottomSheet(close) {
        if (sheet is RoundSheet.Premium) {
            GamePremiumSheet(
                sheet.deck,
                {
                    close()
                    routes.onPremium()
                },
                close,
            )
        } else {
            ComfortSheet(
                state.explore?.myComfort ?: 2,
                state.explore?.comfort ?: 2,
                state.people.partner,
                state.comfortFailed,
                viewModel::onPickComfort,
                close,
            )
        }
    }
}

internal class IntroActions(
    val onClose: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onMode: (live: Boolean) -> Unit = {},
    val onComfort: () -> Unit = {},
    val onStart: () -> Unit = {},
)

@Composable
internal fun IntroContent(
    state: IntroUiState,
    actions: IntroActions,
    modifier: Modifier = Modifier,
) {
    val deck = state.deck
    val type = deck?.type
    Box(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        if (deck != null && type != null) {
            Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                IntroPage(deck, type, state, actions, Modifier.weight(1f))
                IntroFooter(deck, state, actions)
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(
                        FloveTheme.spacing.screen,
                    ).padding(top = FloveTheme.spacing.s10),
            ) {
                if (state.failed || state.explore != null) {
                    EmptyState(
                        stringResource(R.string.round_failed),
                        stringResource(R.string.round_failed_text),
                        image = { SceneArt(Scene.Cloud, size = FloveTheme.sizes.sceneEmpty) },
                        action = { FloveButton(stringResource(R.string.round_retry), actions.onRetry) },
                    )
                } else {
                    SkeletonBox(Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
        FloatingClose(actions.onClose)
    }
}

@Composable
private fun IntroPage(
    deck: GameDeck,
    type: GameType,
    state: IntroUiState,
    actions: IntroActions,
    modifier: Modifier = Modifier,
) {
    val partner = state.people.partner
    val screen = Modifier.padding(horizontal = FloveTheme.spacing.screen)
    Column(
        modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4),
    ) {
        GameHero(
            type,
            stringResource(type.nameRes),
            deck.title,
            deck.description,
            listOf(
                HeroPill(FloveIcons.Clock, stringResource(R.string.round_minutes, ExploreRules.minutes(type))),
                HeroPill(
                    FloveIcons.Layers,
                    pluralStringResource(R.plurals.round_prompts, state.roundSize, state.roundSize),
                ),
                HeroPill(FloveIcons.Gauge, stringResource(depthRangeRes(deck.minDepth, deck.maxDepth))),
                HeroPill(
                    if (deck.premium) FloveIcons.Crown else FloveIcons.Gift,
                    stringResource(if (deck.premium) UiR.string.game_premium else UiR.string.game_free),
                ),
            ),
        )
        Column(screen) {
            NotedHeader(stringResource(R.string.round_how), null)
            StepList(gameSteps(type, partner, deck.checkUp), type.color)
        }
        KindNote(
            AnnotatedString(stringResource(kindRes(type, deck.checkUp), partner)),
            FloveIcons.HeartHandshake,
            screen,
        )
        Column(
            screen.padding(bottom = FloveTheme.spacing.s4),
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            NotedHeader(stringResource(R.string.round_mode), null)
            Modes(type, state, actions)
            ListGroup {
                ListRow(
                    stringResource(
                        R.string.round_depth_title,
                        stringResource(depthRes(state.explore?.comfort ?: 2)),
                    ),
                    icon = FloveIcons.SlidersHorizontal,
                    subtitle = stringResource(R.string.round_depth_text),
                    divider = false,
                    onClick = actions.onComfort,
                )
            }
        }
    }
}

private fun kindRes(
    type: GameType,
    checkUp: Boolean,
): Int =
    when (type) {
        GameType.KnowMe -> R.string.round_kind_know_me
        GameType.ThisOrThat -> R.string.round_kind_this_or_that
        GameType.MostLikely -> R.string.round_kind_most_likely
        GameType.DeepTalk -> R.string.round_kind_deep_talk
        GameType.SamePage -> R.string.round_kind_same_page
        GameType.WishList -> R.string.round_kind_wish_list
        GameType.GrowTogether -> if (checkUp) R.string.round_kind_check_up else R.string.round_kind_talk
    }

@Composable
private fun Modes(
    type: GameType,
    state: IntroUiState,
    actions: IntroActions,
) {
    val partner = state.people.partner
    val liveOk =
        state.explore
            ?.types
            ?.firstOrNull { it.key == type.key }
            ?.liveOk == true
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Max).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        val tile = Modifier.weight(1f).fillMaxHeight()
        ModeCard(
            FloveIcons.Clock,
            stringResource(R.string.round_mode_own),
            stringResource(R.string.round_mode_own_text, partner),
            !state.live,
            type.color,
            { actions.onMode(false) },
            tile,
        )
        if (liveOk) {
            ModeCard(
                FloveIcons.Users,
                stringResource(R.string.round_mode_live),
                stringResource(
                    if (state.partnerHere) R.string.round_mode_live_text else R.string.round_mode_live_away,
                    partner,
                ),
                state.live,
                type.color,
                { actions.onMode(true) },
                tile,
                enabled = state.partnerHere,
                badge = if (state.partnerHere) ({ LiveDot() }) else null,
            )
        }
    }
}

@Composable
private fun IntroFooter(
    deck: GameDeck,
    state: IntroUiState,
    actions: IntroActions,
) {
    Column(
        Modifier
            .padding(horizontal = FloveTheme.spacing.screen)
            .padding(top = FloveTheme.spacing.s3, bottom = FloveTheme.spacing.s4),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        FloveButton(
            stringResource(R.string.round_start),
            actions.onStart,
            Modifier.fillMaxWidth(),
            leadingIcon = FloveIcons.Play,
            loading = state.starting,
            enabled = deck.playable,
        )
        Text(
            stringResource(
                when {
                    !deck.playable -> R.string.round_n_deck_empty
                    state.live -> R.string.round_start_live
                    else -> R.string.round_start_push
                },
                state.people.partner,
            ),
            Modifier.fillMaxWidth(),
            style = FloveTheme.type.caption,
            color = FloveTheme.colors.text2,
            textAlign = TextAlign.Center,
        )
    }
}
