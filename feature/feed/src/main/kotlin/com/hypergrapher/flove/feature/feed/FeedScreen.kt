package com.hypergrapher.flove.feature.feed

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.designsystem.CardEdge
import com.hypergrapher.flove.core.designsystem.DateDivider
import com.hypergrapher.flove.core.designsystem.DatePill
import com.hypergrapher.flove.core.designsystem.Dot
import com.hypergrapher.flove.core.designsystem.DotTone
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveBrushes
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.OpenTarget
import com.hypergrapher.flove.core.model.feed.FeedActivity
import com.hypergrapher.flove.core.model.feed.FeedBuilder
import com.hypergrapher.flove.core.model.feed.FeedChip
import com.hypergrapher.flove.core.model.feed.FeedDaySection
import com.hypergrapher.flove.core.model.feed.FeedItem
import com.hypergrapher.flove.core.model.feed.FeedRange
import com.hypergrapher.flove.core.model.feed.FeedRow
import com.hypergrapher.flove.core.model.feed.FeedTargets
import com.hypergrapher.flove.core.model.feed.FeedTypes
import com.hypergrapher.flove.core.model.nav.FeedKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

private const val PILL_HOLD_MS = 1_200L

/**
 * The Feed tab: one timeline of what the partner does, with Needs you, unread and "Include mine".
 * [onOpenTarget] opens where a tapped row leads; the row is marked read first.
 */
@Composable
fun FeedScreen(
    modifier: Modifier = Modifier,
    viewModel: FeedViewModel = hiltViewModel(),
    onOpenTarget: (OpenTarget) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    FeedContent(
        state = state,
        onChip = viewModel::selectChip,
        onIncludeMine = viewModel::toggleIncludeMine,
        onClearFilters = viewModel::clearFilters,
        onToggleActivity = viewModel::toggleActivity,
        onSelectRange = viewModel::selectRange,
        onClearSheet = viewModel::clearSheet,
        onOpen = { row ->
            viewModel.open(row)
            onOpenTarget(FeedTargets.of(row.first.event))
        },
        onMarkAllRead = viewModel::markAllRead,
        modifier = modifier,
    )
}

/** The feed without its ViewModel, so screenshot tests can render any [FeedUiState] (as HomeContent does). */
@Composable
fun FeedContent(
    state: FeedUiState,
    onChip: (FeedChip) -> Unit = {},
    onIncludeMine: () -> Unit = {},
    onClearFilters: () -> Unit = {},
    onToggleActivity: (ActivityType) -> Unit = {},
    onSelectRange: (FeedRange) -> Unit = {},
    onClearSheet: () -> Unit = {},
    onOpen: (FeedRow) -> Unit = {},
    onMarkAllRead: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val s = FloveTheme.spacing
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        FloveTopBar(
            title = stringResource(R.string.feed_title),
            actions = {
                FloveIconButton(
                    icon = FloveIcons.CheckCheck,
                    contentDescription = stringResource(R.string.feed_mark_all_read),
                    onClick = onMarkAllRead,
                )
                Box {
                    FloveIconButton(
                        icon = FloveIcons.SlidersHorizontal,
                        contentDescription = stringResource(R.string.feed_filters),
                        onClick = { sheetOpen = true },
                    )
                    if (state.filters.isActive) {
                        Dot(Modifier.align(Alignment.TopEnd).padding(top = s.s2, end = s.s2))
                    }
                }
            },
        )
        ChipRow(state, onChip, onIncludeMine)
        if (sheetOpen) {
            FeedFilterSheet(
                filters = state.filters,
                onToggleActivity = onToggleActivity,
                onSelectRange = onSelectRange,
                onClear = onClearSheet,
                onDismiss = { sheetOpen = false },
            )
        }
        Spacer(Modifier.size(s.s2))
        when {
            !state.loaded -> {
                Unit
            }

            state.sections.isEmpty() && state.hasEvents -> {
                EmptyState(
                    title = stringResource(R.string.feed_filtered_empty_title),
                    body = stringResource(R.string.feed_filtered_empty_body),
                    action = { FloveButton(stringResource(R.string.feed_clear_filters), onClick = onClearFilters) },
                )
            }

            state.sections.isEmpty() -> {
                EmptyState(
                    title = stringResource(R.string.feed_empty_title),
                    body = stringResource(R.string.feed_empty_body),
                )
            }

            else -> {
                Timeline(state, onOpen)
            }
        }
    }
}

@Composable
private fun ChipRow(
    state: FeedUiState,
    onChip: (FeedChip) -> Unit,
    onIncludeMine: () -> Unit,
) {
    val s = FloveTheme.spacing
    val f = state.filters
    LazyRow(
        contentPadding = PaddingValues(horizontal = s.s4),
        horizontalArrangement = Arrangement.spacedBy(s.s2),
    ) {
        item {
            FloveChip(
                stringResource(R.string.feed_chip_all),
                selected = f.chip == FeedChip.All,
                onClick = { onChip(FeedChip.All) },
            )
        }
        item {
            FloveChip(
                stringResource(R.string.feed_chip_needs_you),
                selected = f.chip == FeedChip.NeedsYou,
                count = state.needsYouCount.takeIf { it > 0 },
                onClick = { onChip(FeedChip.NeedsYou) },
            )
        }
        item {
            FloveChip(
                stringResource(R.string.feed_chip_unread),
                selected = f.chip == FeedChip.Unread,
                count = state.unreadCount.takeIf { it > 0 },
                onClick = { onChip(FeedChip.Unread) },
            )
        }
        item {
            FloveChip(
                stringResource(R.string.feed_chip_include_mine),
                selected = f.includeMine,
                onClick = onIncludeMine,
            )
        }
    }
}

@Composable
private fun Timeline(
    state: FeedUiState,
    onOpen: (FeedRow) -> Unit,
) {
    val s = FloveTheme.spacing
    val listState = rememberLazyListState()
    val pillDay by remember(state.sections) {
        derivedStateOf { FeedBuilder.dayAtListIndex(state.sections, listState.firstVisibleItemIndex) }
    }
    val scrolling by remember { derivedStateOf { listState.isScrollInProgress } }
    var pillShown by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val topKey =
        state.sections
            .firstOrNull()
            ?.rows
            ?.firstOrNull()
            ?.key
    var lastTopKey by remember { mutableStateOf<String?>(null) }
    var newActivity by remember { mutableStateOf(false) }
    // New rows at the top while the list is scrolled down: offer a pill instead of moving the list.
    LaunchedEffect(state.sections) {
        val previous = lastTopKey
        lastTopKey = topKey
        val keys = state.sections.flatMap { section -> section.rows.map { it.key } }.toSet()
        val insertedAtTop = previous != null && topKey != previous && previous in keys
        if (insertedAtTop && listState.firstVisibleItemIndex > 0) {
            newActivity = true
        }
    }
    LaunchedEffect(listState.firstVisibleItemIndex) {
        if (listState.firstVisibleItemIndex == 0) newActivity = false
    }
    LaunchedEffect(scrolling) {
        if (scrolling) {
            pillShown = true
        } else {
            delay(PILL_HOLD_MS)
            pillShown = false
        }
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = s.s4, vertical = s.s3),
            verticalArrangement = Arrangement.spacedBy(s.s2),
        ) {
            state.sections.forEach { section ->
                item(key = "day-${section.day}") {
                    DateDivider(
                        dayLabel(section.day, state.today),
                        modifier = Modifier.padding(vertical = s.s2),
                    )
                }
                items(section.rows, key = { it.key }) { row ->
                    FeedRowView(row, state.me, state.partnerName, onOpen = { onOpen(row) })
                }
            }
        }
        pillDay?.let { day ->
            DatePill(
                text = dayLabel(day, state.today),
                visible = pillShown,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = s.s2),
            )
        }
        if (newActivity) {
            FloveButton(
                text = stringResource(R.string.feed_new_activity),
                onClick = {
                    newActivity = false
                    scope.launch { listState.animateScrollToItem(0) }
                },
                size = FloveButtonSize.Small,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = s.s4),
            )
        }
    }
}

@Composable
private fun dayLabel(
    day: LocalDate,
    today: LocalDate,
): String =
    when (day) {
        today -> {
            stringResource(R.string.feed_day_today)
        }

        today.minusDays(1) -> {
            stringResource(R.string.feed_day_yesterday)
        }

        else -> {
            remember(day) {
                day
                    .format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))
                    .replaceFirstChar { it.titlecase(Locale.getDefault()) }
            }
        }
    }

@Composable
private fun FeedRowView(
    row: FeedRow,
    me: String,
    partner: String,
    onOpen: () -> Unit,
) {
    val s = FloveTheme.spacing
    val item = row.first
    val needsYou = item.needsYou
    val activity = FeedActivity.of(item.event.type, item.event.subjectType)
    FloveCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpen,
    ) {
        if (needsYou) {
            CardEdge(FloveBrushes.love)
        }
        Row(
            Modifier.fillMaxWidth().padding(
                start = if (needsYou) s.s4 else s.s3,
                end = s.s3,
                top = s.s3,
                bottom = s.s3,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(activity.icon, tint = activity.color)
            Spacer(Modifier.size(s.s3))
            Column(Modifier.weight(1f)) {
                Text(
                    rowTitle(row, me, partner),
                    style = FloveTheme.type.label,
                    color = FloveTheme.colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    timeLabel(item),
                    style = FloveTheme.type.caption,
                    color = FloveTheme.colors.text3,
                )
            }
            if (needsYou) {
                Spacer(Modifier.size(s.s2))
                FloveButton(
                    text =
                        stringResource(
                            if (item.event.type == FeedTypes.QUESTION_ANSWERED) {
                                R.string.feed_action_answer
                            } else {
                                R.string.feed_action_open
                            },
                        ),
                    onClick = onOpen,
                    size = FloveButtonSize.Small,
                )
            } else if (item.unread) {
                Dot(tone = DotTone.Rose)
            }
        }
    }
}

@Composable
private fun rowTitle(
    row: FeedRow,
    me: String,
    partner: String,
): String {
    val first = row.first.event
    val mine = first.actorId == me
    val who = partner.ifBlank { stringResource(R.string.feed_partner_fallback) }
    val context = LocalContext.current
    return when (row) {
        is FeedRow.ThreadRun -> {
            if (mine) {
                stringResource(R.string.feed_thread_message_mine)
            } else {
                context.resources.getQuantityString(R.plurals.feed_thread_run, row.items.size, who, row.items.size)
            }
        }

        is FeedRow.Single -> {
            when (first.type) {
                FeedTypes.QUESTION_ANSWERED -> {
                    if (mine) {
                        stringResource(R.string.feed_question_answered_mine)
                    } else {
                        stringResource(R.string.feed_question_answered, who)
                    }
                }

                FeedTypes.QUESTIONS_COMPLETED -> {
                    stringResource(R.string.feed_questions_completed)
                }

                FeedTypes.PAIRED -> {
                    stringResource(R.string.feed_paired, who)
                }

                FeedTypes.THREAD_MESSAGE -> {
                    if (mine) {
                        stringResource(R.string.feed_thread_message_mine)
                    } else {
                        stringResource(R.string.feed_thread_message, who)
                    }
                }

                else -> {
                    stringResource(R.string.feed_generic)
                }
            }
        }
    }
}

@Composable
private fun timeLabel(item: FeedItem): String {
    val context = LocalContext.current
    return remember(item.event.createdAt) {
        DateFormat.getTimeFormat(context).format(Date.from(item.event.createdAt))
    }
}

/** Registers this tab's root destination with the app's Navigation 3 host. */
fun EntryProviderScope<NavKey>.feedEntry(onOpenTarget: (OpenTarget) -> Unit = {}) {
    entry<FeedKey> { FeedScreen(onOpenTarget = onOpenTarget) }
}
