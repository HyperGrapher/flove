package com.hypergrapher.flove.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SkeletonBox
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.NotedHeader
import com.hypergrapher.flove.core.designsystem.games.RoundLook
import com.hypergrapher.flove.core.designsystem.games.RoundRow
import com.hypergrapher.flove.core.designsystem.games.TypeTab
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.RoundCard
import com.hypergrapher.flove.core.ui.games.PlayableTypes
import com.hypergrapher.flove.core.ui.games.dayText
import com.hypergrapher.flove.core.ui.games.nameRes
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

@Composable
internal fun HistoryRoute(
    type: GameType?,
    routes: ExploreRoutes,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<HistoryViewModel, HistoryViewModel.Factory> { it.create(type) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    HistoryContent(
        state,
        Instant.now(),
        routes,
        onFilter = viewModel::onFilter,
        onMore = viewModel::onMore,
        onRetry = viewModel::onRetry,
        onBack = onBack,
        modifier = modifier,
    )
}

/** Our games: the numbers of us two, what is still open, then every finished round by month. */
@Composable
internal fun HistoryContent(
    state: HistoryUiState,
    now: Instant,
    routes: ExploreRoutes,
    onFilter: (GameType?) -> Unit,
    onMore: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val list = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 }
    }
    val atEnd by remember {
        derivedStateOf {
            val info = list.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 2
        }
    }
    LaunchedEffect(atEnd, state.rounds.size) { if (atEnd) onMore() }
    Column(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        FloveTopBar(
            stringResource(R.string.explore_history_title),
            subtitle = stringResource(R.string.explore_history_subtitle),
            scrolled = scrolled,
            onBack = onBack,
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            list,
            PaddingValues(
                start = FloveTheme.spacing.screen,
                end = FloveTheme.spacing.screen,
                top = FloveTheme.spacing.s2,
                bottom =
                    FloveTheme.spacing.s8 + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            if (state.story.rounds > 0) item("story") { StoryChartCard(state.story, null, sparkline = false) }
            state.timeline?.let { item("charts") { HistoryCharts(it, now) } }
            openRounds(state, now, routes)
            item("filters") { Filters(state.filter, onFilter) }
            months(state, now, routes)
            footer(state, routes, onRetry)
        }
    }
}

private fun LazyListScope.openRounds(
    state: HistoryUiState,
    now: Instant,
    routes: ExploreRoutes,
) {
    if (state.open.isEmpty()) return
    item("open") {
        NotedHeader(
            stringResource(R.string.explore_history_open),
            null,
            Modifier.padding(top = FloveTheme.spacing.s2),
        )
    }
    items(state.open, { "open-" + it.id }) { round ->
        val type = round.type ?: return@items
        val (strong, rest) = statusLine(round, state.people)
        RoundRow(
            RoundLook(
                type,
                round.title,
                stringResource(
                    R.string.explore_deck_meta,
                    stringResource(type.nameRes),
                    stringResource(R.string.explore_history_started, dayText(round.createdAt, now)),
                ),
                strong.orEmpty() + rest,
                open = true,
            ),
            { routes.onRound(round.id) },
        )
    }
}

private fun LazyListScope.months(
    state: HistoryUiState,
    now: Instant,
    routes: ExploreRoutes,
) {
    val zone = ZoneId.systemDefault()
    state.rounds.groupBy { YearMonth.from((it.completedAt ?: it.createdAt).atZone(zone)) }.forEach { (month, rounds) ->
        item("month-$month") {
            Text(
                monthText(rounds.first().at()).uppercase(),
                Modifier.padding(top = FloveTheme.spacing.s2).semantics { heading() },
                style = FloveTheme.type.eyebrow,
                color = FloveTheme.colors.text2,
            )
        }
        items(rounds, { it.id }) { round ->
            round.type?.let {
                RoundRow(
                    finishedLook(round, it, now),
                    { routes.onRound(round.id) },
                    Modifier.animateItem(),
                )
            }
        }
    }
}

private fun RoundCard.at() = completedAt ?: createdAt

private fun LazyListScope.footer(
    state: HistoryUiState,
    routes: ExploreRoutes,
    onRetry: () -> Unit,
) {
    if (state.loading) {
        items(if (state.rounds.isEmpty()) SKELETONS else 1) {
            SkeletonBox(Modifier.fillMaxWidth().height(FloveTheme.sizes.memoryPhoto))
        }
    }
    if (state.failed) {
        item("failed") {
            EmptyState(
                stringResource(R.string.explore_history_failed),
                stringResource(R.string.explore_loading_failed_text),
                image = { SceneArt(Scene.Cloud, size = FloveTheme.sizes.sceneEmpty) },
                action = { FloveButton(stringResource(R.string.explore_retry), onRetry) },
            )
        }
    }
    if (!state.loading && !state.failed && state.rounds.isEmpty()) {
        item("empty") {
            EmptyState(
                stringResource(R.string.explore_history_empty),
                stringResource(R.string.explore_history_empty_text),
                image = { SceneArt(Scene.Questions, size = FloveTheme.sizes.sceneEmpty) },
            )
        }
    }
    if (state.hidden > 0 && !state.more && !state.loading) {
        item("hidden") {
            Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
                KindNote(
                    AnnotatedString(pluralStringResource(R.plurals.explore_history_hidden, state.hidden, state.hidden)),
                    FloveIcons.Crown,
                    tint = FloveTheme.colors.peach,
                )
                FloveButton(
                    stringResource(com.hypergrapher.flove.core.ui.R.string.game_premium_see),
                    routes.onPremium,
                    Modifier.fillMaxWidth(),
                    variant = FloveButtonVariant.Premium,
                    leadingIcon = FloveIcons.Crown,
                )
            }
        }
    }
}

@Composable
private fun Filters(
    selected: GameType?,
    onFilter: (GameType?) -> Unit,
) {
    Row(
        Modifier.padding(top = FloveTheme.spacing.s2).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        FloveChip(stringResource(R.string.explore_history_all), selected == null, { onFilter(null) })
        PlayableTypes.forEach { type ->
            TypeTab(type, stringResource(type.nameRes), selected == type, { onFilter(type) })
        }
    }
}

private const val SKELETONS = 4
