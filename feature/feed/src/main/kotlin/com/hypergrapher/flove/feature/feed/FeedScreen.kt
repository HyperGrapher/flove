package com.hypergrapher.flove.feature.feed

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.designsystem.DatePill
import com.hypergrapher.flove.core.designsystem.DayDivider
import com.hypergrapher.flove.core.designsystem.Dot
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTabBarDefaults
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.OpenTarget
import com.hypergrapher.flove.core.model.feed.FeedBuilder
import com.hypergrapher.flove.core.model.feed.FeedChip
import com.hypergrapher.flove.core.model.feed.FeedRange
import com.hypergrapher.flove.core.model.feed.FeedRow
import com.hypergrapher.flove.core.model.feed.FeedTargets
import com.hypergrapher.flove.core.model.nav.FeedKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val PILL_HOLD_MS = 1_200L
private const val RECENT_DAYS = 6L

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
        onHeart = viewModel::heart,
        onMarkAllRead = viewModel::markAllRead,
        onUndoMarkAllRead = viewModel::undoMarkAllRead,
        onGoToQuestions = { onOpenTarget(OpenTarget.Questions) },
        modifier = modifier,
    )
}

/** Screenshot tests set these to show states that need scrolling or time: the date pill and "New activity". */
data class FeedPreview(
    val datePill: Boolean = false,
    val newActivity: Boolean = false,
    val scrollToEnd: Boolean = false,
)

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
    onHeart: (String) -> Unit = {},
    onMarkAllRead: () -> Unit = {},
    onUndoMarkAllRead: () -> Unit = {},
    onGoToQuestions: () -> Unit = {},
    modifier: Modifier = Modifier,
    initialSheetOpen: Boolean = false,
    preview: FeedPreview = FeedPreview(),
) {
    val s = FloveTheme.spacing
    var sheetOpen by rememberSaveable { mutableStateOf(initialSheetOpen) }
    Box(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        Column(Modifier.fillMaxSize()) {
            FeedHeader(state, onMarkAllRead, onFilters = { sheetOpen = true })
            ChipRow(state, onChip, onIncludeMine)
            Spacer(Modifier.size(s.s2))
            when {
                !state.loaded -> {
                    Unit
                }

                state.sections.isEmpty() && state.hasEvents -> {
                    EmptyState(
                        title = stringResource(R.string.feed_filtered_empty_title),
                        body = stringResource(R.string.feed_filtered_empty_body),
                        image = { SceneArt(Scene.Bubbles, size = FloveTheme.sizes.sceneEmpty) },
                        action = {
                            FloveButton(
                                stringResource(R.string.feed_clear_filters),
                                onClick = onClearFilters,
                                variant = FloveButtonVariant.Tonal,
                                size = FloveButtonSize.Small,
                            )
                        },
                    )
                }

                state.sections.isEmpty() -> {
                    EmptyState(
                        title = stringResource(R.string.feed_empty_title),
                        body = stringResource(R.string.feed_empty_body),
                        image = { SceneArt(Scene.Questions, size = FloveTheme.sizes.sceneEmpty) },
                        action = {
                            FloveButton(
                                stringResource(R.string.feed_empty_action),
                                onClick = onGoToQuestions,
                                size = FloveButtonSize.Small,
                            )
                        },
                    )
                }

                else -> {
                    Timeline(state, onOpen, onHeart, preview)
                }
            }
        }
        if (state.undoVisible) {
            UndoBar(
                onUndo = onUndoMarkAllRead,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = FloveTabBarDefaults.contentBottomPadding),
            )
        }
        if (sheetOpen) {
            FeedFilterSheet(
                filters = state.filters,
                onToggleActivity = onToggleActivity,
                onSelectRange = onSelectRange,
                onClear = onClearSheet,
                onDismiss = { sheetOpen = false },
            )
        }
    }
}

@Composable
private fun FeedHeader(
    state: FeedUiState,
    onMarkAllRead: () -> Unit,
    onFilters: () -> Unit,
) {
    val s = FloveTheme.spacing
    FloveTopBar(
        title = stringResource(R.string.feed_title),
        subtitle =
            if (state.partnerName.isBlank()) {
                stringResource(R.string.feed_subtitle_fallback)
            } else {
                stringResource(R.string.feed_subtitle, state.partnerName)
            },
        actions = {
            FloveButton(
                text = stringResource(R.string.feed_mark_all_read_short),
                onClick = onMarkAllRead,
                variant = FloveButtonVariant.Ghost,
                size = FloveButtonSize.Small,
                leadingIcon = FloveIcons.CheckCheck,
            )
            Box {
                FloveIconButton(
                    icon = FloveIcons.SlidersHorizontal,
                    contentDescription = stringResource(R.string.feed_filters),
                    onClick = onFilters,
                    filled = true,
                )
                if (state.filters.isActive) {
                    Dot(Modifier.align(Alignment.TopEnd).padding(top = s.s2, end = s.s2))
                }
            }
        },
    )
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
                icon = FloveIcons.HandHeart,
                onClick = { onChip(FeedChip.NeedsYou) },
            )
        }
        item {
            FloveChip(
                stringResource(R.string.feed_chip_unread),
                selected = f.chip == FeedChip.Unread,
                count = state.unreadCount.takeIf { it > 0 },
                icon = FloveIcons.Eye,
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
    onHeart: (String) -> Unit,
    preview: FeedPreview,
) {
    val s = FloveTheme.spacing
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val pills = rememberTimelinePills(state, listState, preview)
    val tabBarPadding = FloveTabBarDefaults.contentBottomPadding
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = s.s2, bottom = tabBarPadding),
        ) {
            state.sections.forEach { section ->
                item(key = "day-${section.day}") {
                    val (label, secondary) = dayLabels(section.day, state.today)
                    DayDivider(label, Modifier.padding(start = s.s5, end = s.s4, top = s.s4, bottom = s.s1), secondary)
                }
                items(section.rows, key = { it.key }) { row ->
                    FeedRowView(
                        row = row,
                        me = state.me,
                        partner = state.partnerName,
                        now = state.now,
                        lastInDay = row === section.rows.last(),
                        onOpen = { onOpen(row) },
                        heartedNow = row.first.event.subjectId in state.heartedNow,
                        onHeart = {
                            row.first.event.subjectId
                                ?.let(onHeart)
                        },
                    )
                }
            }
        }
        pills.day?.let { day ->
            val (label, secondary) = dayLabels(day, state.today)
            DatePill(
                text = listOfNotNull(label, secondary).joinToString(" · "),
                visible = pills.dateShown || preview.datePill,
                icon = FloveIcons.Calendar,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = s.s2),
            )
        }
        if (pills.newActivity) {
            FloveButton(
                text = stringResource(R.string.feed_new_activity),
                onClick = {
                    pills.newActivity = false
                    scope.launch { listState.animateScrollToItem(0) }
                },
                size = FloveButtonSize.Small,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = tabBarPadding + if (state.undoVisible) s.s10 + s.s6 else 0.dp),
            )
        }
    }
}

/** What the floating pills show: the day under the top edge, and "New activity" while scrolled down. */
@Stable
private class TimelinePills(
    dayState: State<LocalDate?>,
    dateShownState: State<Boolean>,
    private val newActivityState: MutableState<Boolean>,
) {
    val day by dayState
    val dateShown by dateShownState
    var newActivity: Boolean
        get() = newActivityState.value
        set(value) {
            newActivityState.value = value
        }
}

@Composable
private fun rememberTimelinePills(
    state: FeedUiState,
    listState: LazyListState,
    preview: FeedPreview,
): TimelinePills {
    val day =
        remember(state.sections) {
            derivedStateOf { FeedBuilder.dayAtListIndex(state.sections, listState.firstVisibleItemIndex) }
        }
    val scrolling by remember { derivedStateOf { listState.isScrollInProgress } }
    val dateShown = remember { mutableStateOf(false) }
    val newActivity = remember { mutableStateOf(preview.newActivity) }
    val topEventId =
        state.sections
            .firstOrNull()
            ?.rows
            ?.firstOrNull()
            ?.first
            ?.event
            ?.id
    var lastTopEventId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(preview.scrollToEnd) {
        if (preview.scrollToEnd) listState.scrollToItem(Int.MAX_VALUE)
    }
    // New rows at the top while the list is scrolled down: offer a pill instead of moving the list. The newest event
    // is compared, not the row key: a message that joins an existing thread row also counts (review M08 L4).
    LaunchedEffect(state.sections) {
        val previous = lastTopEventId
        lastTopEventId = topEventId
        val known = state.sections.flatMap { section -> section.rows.flatMap { it.eventIds } }.toSet()
        val insertedAtTop = previous != null && topEventId != previous && previous in known
        if (insertedAtTop && listState.firstVisibleItemIndex > 0) newActivity.value = true
    }
    LaunchedEffect(listState.firstVisibleItemIndex) {
        if (listState.firstVisibleItemIndex == 0) newActivity.value = false
    }
    LaunchedEffect(scrolling) {
        if (scrolling) {
            dateShown.value = true
        } else {
            delay(PILL_HOLD_MS)
            dateShown.value = false
        }
    }
    return remember { TimelinePills(day, dateShown, newActivity) }
}

/** "Marked as read" with an Undo button, above the tab bar. */
@Composable
private fun UndoBar(
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val s = FloveTheme.spacing
    val shape = RoundedCornerShape(FloveTheme.radii.lg)
    Row(
        modifier
            .padding(horizontal = s.screen)
            .background(c.card2.copy(alpha = 0.96f), shape)
            .border(1.dp, c.line2, shape)
            .padding(start = s.s4, end = s.s2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(s.s2),
    ) {
        Text(stringResource(R.string.feed_marked_read), style = FloveTheme.type.small, color = c.text)
        FloveButton(
            text = stringResource(R.string.feed_undo),
            onClick = onUndo,
            variant = FloveButtonVariant.Ghost,
            size = FloveButtonSize.Small,
        )
    }
}

/**
 * The bold label and the quieter date of a day header: "Today · Wed, Dec 16", "Monday · Dec 14", and for days older
 * than a week the full localized date. The patterns come from the phone's locale (docs/design/08-i18n.md).
 */
@Composable
private fun dayLabels(
    day: LocalDate,
    today: LocalDate,
): Pair<String, String?> {
    val locale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val today0 = stringResource(R.string.feed_day_today)
    val yesterday0 = stringResource(R.string.feed_day_yesterday)
    return remember(day, today, locale, today0, yesterday0) {
        fun fmt(skeleton: String) =
            DateTimeFormatter
                .ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
                .format(day)
                .replaceFirstChar { it.titlecase(locale) }
        when {
            day == today -> today0 to fmt("EEEdMMM")
            day == today.minusDays(1) -> yesterday0 to fmt("EEEdMMM")
            !day.isBefore(today.minusDays(RECENT_DAYS)) -> fmt("EEEE") to fmt("dMMM")
            else -> fmt("EEEEdMMMM") to null
        }
    }
}

/** Registers this tab's root destination with the app's Navigation 3 host. */
fun EntryProviderScope<NavKey>.feedEntry(onOpenTarget: (OpenTarget) -> Unit = {}) {
    entry<FeedKey> { FeedScreen(onOpenTarget = onOpenTarget) }
}
