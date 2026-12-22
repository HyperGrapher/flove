package com.hypergrapher.flove.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.R as DsR
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.games.BigDeckCard
import com.hypergrapher.flove.core.designsystem.games.DepthBar
import com.hypergrapher.flove.core.designsystem.games.GameHero
import com.hypergrapher.flove.core.designsystem.games.HeroPill
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.NotedHeader
import com.hypergrapher.flove.core.designsystem.games.RoundRow
import com.hypergrapher.flove.core.designsystem.games.StepList
import com.hypergrapher.flove.core.designsystem.games.TypeTab
import com.hypergrapher.flove.core.designsystem.games.color
import com.hypergrapher.flove.core.designsystem.games.depthRange
import com.hypergrapher.flove.core.model.games.ExploreRules
import com.hypergrapher.flove.core.model.games.GameDeck
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.ui.R as UiR
import com.hypergrapher.flove.core.ui.games.PlayableTypes
import com.hypergrapher.flove.core.ui.games.areaRes
import com.hypergrapher.flove.core.ui.games.depthRangeRes
import com.hypergrapher.flove.core.ui.games.gameSteps
import com.hypergrapher.flove.core.ui.games.lineRes
import com.hypergrapher.flove.core.ui.games.nameRes
import com.hypergrapher.flove.core.ui.games.partner

/** One page per game type (docs/design/13-explore-games.md §6). The tabs change the type in place. */
@Composable
internal fun GameTypeRoute(
    first: GameType,
    routes: ExploreRoutes,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    var type by rememberSaveable { mutableStateOf(first) }
    val history =
        hiltViewModel<HistoryViewModel, HistoryViewModel.Factory>(key = "type-history") { it.create(first) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val rounds by history.state.collectAsStateWithLifecycle()
    ExploreEffects(viewModel, routes)
    Box(modifier.fillMaxSize()) {
        GameTypeContent(
            type,
            state,
            rounds,
            routes,
            ExploreActions(
                onPrompts = viewModel::onPrompts,
                onUnlock = viewModel::onUnlock,
                onStart = { viewModel.onStart(it, intro = true) },
            ),
            onType = {
                type = it
                history.onFilter(it)
            },
            onBack = onBack,
        )
        ExploreOverlays(state, viewModel, routes, introFirst = true)
    }
}

@Composable
internal fun GameTypeContent(
    type: GameType,
    state: ExploreUiState,
    rounds: HistoryUiState,
    routes: ExploreRoutes,
    actions: ExploreActions,
    onType: (GameType) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val screen = Modifier.padding(horizontal = FloveTheme.spacing.screen)
    val info = state.explore?.types?.firstOrNull { it.key == type.key }
    Box(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s5),
        ) {
            GameHero(
                type,
                stringResource(type.areaRes),
                stringResource(type.nameRes),
                stringResource(type.lineRes),
                listOfNotNull(
                    HeroPill(
                        FloveIcons.Clock,
                        stringResource(R.string.explore_type_minutes, ExploreRules.minutes(type)),
                    ),
                    info?.let { HeroPill(FloveIcons.Layers, stringResource(R.string.explore_type_size, it.roundSize)) },
                    HeroPill(FloveIcons.Users, stringResource(R.string.explore_type_modes)).takeIf {
                        info?.liveOk !=
                            false
                    },
                ),
            ) {
                DepthBar(
                    type.depthRange,
                    type.color,
                    stringResource(UiR.string.game_depth_scale_light),
                    stringResource(UiR.string.game_depth_scale_deep),
                    Modifier.padding(
                        top = FloveTheme.spacing.s4,
                        start = FloveTheme.spacing.s10,
                        end = FloveTheme.spacing.s10,
                    ),
                )
            }
            TypeTabs(type, onType)
            Column(screen) {
                NotedHeader(stringResource(R.string.explore_type_how), null)
                androidx.compose.runtime.key(type) { StepList(gameSteps(type, state.people.partner), type.color) }
            }
            Column(screen, verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
                NotedHeader(
                    stringResource(R.string.explore_type_decks_title),
                    stringResource(R.string.explore_type_decks_note),
                )
                state.explore
                    ?.decks
                    .orEmpty()
                    .filter { it.typeKey == type.key }
                    .forEach { TypeDeck(it, type, state, actions) }
            }
            YourRounds(type, state, rounds, routes, screen)
        }
        FloveIconButton(
            FloveIcons.ArrowLeft,
            stringResource(DsR.string.cd_back),
            onBack,
            Modifier
                .statusBarsPadding()
                .padding(FloveTheme.spacing.s2)
                .background(FloveTheme.colors.surface, CircleShape),
            filled = true,
        )
    }
}

@Composable
private fun TypeTabs(
    type: GameType,
    onType: (GameType) -> Unit,
) {
    Row(
        Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = FloveTheme.spacing.screen)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        // the open type first, so it is always in view
        (listOf(type) + (PlayableTypes - type)).forEach {
            androidx.compose.runtime.key(it) { TypeTab(it, stringResource(it.nameRes), it == type, { onType(it) }) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TypeDeck(
    deck: GameDeck,
    type: GameType,
    state: ExploreUiState,
    actions: ExploreActions,
) {
    val premium = state.explore?.premium == true
    val open = ExploreRules.canStart(deck, premium)
    val tier = stringResource(if (deck.premium) UiR.string.game_premium else UiR.string.game_free)
    BigDeckCard(
        deckLook(deck, type, premium, long = true),
        listOf(tier, stringResource(depthRangeRes(deck.minDepth, deck.maxDepth))),
        { actions.onPrompts(deck) },
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            FloveButton(
                stringResource(R.string.explore_see_prompts),
                { actions.onPrompts(deck) },
                size = FloveButtonSize.Small,
                variant = FloveButtonVariant.Tonal,
                leadingIcon = FloveIcons.List,
            )
            if (open) {
                FloveButton(
                    stringResource(if (deck.openRound != null) R.string.explore_continue else R.string.explore_start),
                    { actions.onStart(deck) },
                    size = FloveButtonSize.Small,
                    leadingIcon = FloveIcons.Play,
                    loading = state.starting == deck.key,
                    enabled = deck.playable || deck.openRound != null,
                )
            } else {
                FloveButton(
                    stringResource(R.string.explore_unlock),
                    { actions.onUnlock(deck) },
                    size = FloveButtonSize.Small,
                    variant = FloveButtonVariant.Premium,
                    leadingIcon = FloveIcons.Crown,
                )
            }
        }
    }
}

@Composable
private fun YourRounds(
    type: GameType,
    state: ExploreUiState,
    rounds: HistoryUiState,
    routes: ExploreRoutes,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.padding(bottom = FloveTheme.spacing.s8),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        SectionHeader(
            stringResource(R.string.explore_your_rounds),
            actionText = stringResource(R.string.explore_story_history),
            onAction = { routes.onHistory(type) },
        )
        val mine = rounds.rounds.filter { it.type == type }.take(ROUNDS)
        mine.forEach {
            RoundRow(finishedLook(it, type, state.now, showType = false), { routes.onRound(it.id) }, plate = false)
        }
        if (mine.isEmpty() && !rounds.loading) {
            KindNote(
                AnnotatedString(stringResource(R.string.explore_no_rounds)),
                FloveIcons.Sparkles,
                tint = type.color,
            )
        }
    }
}

private const val ROUNDS = 5
