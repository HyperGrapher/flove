package com.hypergrapher.flove.feature.memories

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.designsystem.BigLoveButton
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTabBarDefaults
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.PhotoStack
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SegmentedControl
import com.hypergrapher.flove.core.designsystem.SkeletonBox
import com.hypergrapher.flove.core.designsystem.TimelineStop
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.MemoryGrouping
import com.hypergrapher.flove.core.model.memories.MemoryMonth
import com.hypergrapher.flove.core.model.memories.smallPhotoPath
import com.hypergrapher.flove.core.model.nav.MemoriesKey
import com.hypergrapher.flove.core.premium.PremiumFeature
import java.util.Locale

/**
 * The Memories tab (M11, mockup `11-memories.html`): "On this day", the memories as a timeline or a grid,
 * and the add button.
 */
@Composable
fun MemoriesRoute(
    onOpenMemory: (String) -> Unit,
    onAddMemory: () -> Unit,
    onOpenPremium: (PremiumFeature) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MemoriesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    MemoriesContent(
        state = state,
        onView = viewModel::selectView,
        onOpenMemory = onOpenMemory,
        onAddMemory = onAddMemory,
        onOpenPremium = onOpenPremium,
        modifier = modifier,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MemoriesContent(
    state: MemoriesUiState,
    onView: (MemoriesView) -> Unit,
    onOpenMemory: (String) -> Unit,
    onAddMemory: () -> Unit,
    onOpenPremium: (PremiumFeature) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 ||
                listState.firstVisibleItemScrollOffset > 0
        }
    }
    val memories = state.memories
    val months = remember(memories) { memories?.let(MemoryGrouping::byMonth).orEmpty() }
    val viewOptions =
        listOf(
            stringResource(R.string.memories_view_timeline),
            stringResource(R.string.memories_view_grid),
            stringResource(R.string.memories_view_places),
        )
    Box(modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize()) {
            FloveTopBar(
                title = stringResource(R.string.memories_title),
                subtitle = memories?.let { pluralStringResource(R.plurals.memories_moments, it.size, it.size) },
                scrolled = scrolled && state.view != MemoriesView.Places,
            )
            if (state.view == MemoriesView.Places) {
                ViewSwitch(viewOptions, state.view, onView)
                if (state.premium) {
                    MemoryMap(state, onOpenMemory, Modifier.weight(1f).fillMaxWidth())
                } else {
                    PlacesTeaser({ onOpenPremium(PremiumFeature.MemoryPlaces) }, Modifier.weight(1f))
                }
                return@Column
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding =
                    androidx.compose.foundation.layout.PaddingValues(
                        bottom =
                            if (memories != null) {
                                FloveTabBarDefaults.contentBottomPaddingWithAction
                            } else {
                                FloveTabBarDefaults.contentBottomPadding
                            },
                    ),
            ) {
                item(key = "view") {
                    ViewSwitch(viewOptions, state.view, onView)
                }
                state.onThisDay?.let { onThisDay ->
                    item(key = "on-this-day") {
                        OnThisDayCard(
                            memory = onThisDay,
                            photoUrl = onThisDay.coverPath?.let { state.urls[smallPhotoPath(it)] },
                            onClick = { onOpenMemory(onThisDay.id) },
                            modifier = Modifier.padding(horizontal = spacing.screen, vertical = spacing.s2),
                        )
                    }
                }
                memoryList(state, memories, months, locale, onOpenMemory)
            }
        }
        if (memories != null) AddMemoryButton(onAddMemory)
    }
}

@Composable
private fun ViewSwitch(
    options: List<String>,
    view: MemoriesView,
    onView: (MemoriesView) -> Unit,
) {
    SegmentedControl(
        options = options,
        selectedIndex = view.ordinal,
        onSelect = { onView(MemoriesView.entries[it]) },
        modifier = Modifier.padding(horizontal = FloveTheme.spacing.screen, vertical = FloveTheme.spacing.s2),
    )
}

/** The list's body: placeholders while it loads, the empty state, or the months with their memories. */
private fun LazyListScope.memoryList(
    state: MemoriesUiState,
    memories: List<Memory>?,
    months: List<MemoryMonth>,
    locale: Locale,
    onOpenMemory: (String) -> Unit,
) {
    when {
        memories == null -> {
            items(count = 3, key = { "loading-$it" }) {
                SkeletonBox(
                    Modifier
                        .padding(horizontal = FloveTheme.spacing.screen, vertical = FloveTheme.spacing.s2)
                        .fillMaxWidth()
                        .height(FloveTheme.sizes.memoryPhoto),
                    shape = RoundedCornerShape(FloveTheme.radii.xl),
                )
            }
        }

        memories.isEmpty() -> {
            item(key = "empty") {
                EmptyState(
                    title = stringResource(R.string.memories_empty_title),
                    body = stringResource(R.string.memories_empty_body, state.photoLimit),
                    modifier =
                        Modifier.padding(
                            horizontal = FloveTheme.spacing.screen,
                            vertical = FloveTheme.spacing.s8,
                        ),
                    image = { SceneArt(Scene.Photos, size = FloveTheme.sizes.sceneEmpty) },
                )
            }
        }

        else -> {
            months.forEach { month ->
                stickyHeader(key = "month-${month.year}-${month.month}") {
                    MonthHeader(MemoryFormat.monthHeading(month.year, month.month, locale))
                }
                itemsIndexed(month.memories, key = { _, memory -> memory.id }) { index, memory ->
                    if (state.view != MemoriesView.Grid) {
                        MemoryRow(
                            memory,
                            state,
                            onOpen = onOpenMemory,
                            last = month == months.last() && index == month.memories.lastIndex,
                        )
                    } else {
                        MemoryGridBlock(memory, state, onOpen = onOpenMemory)
                    }
                }
            }
        }
    }
}

/** The Memories tab's add button: the big love button in a rounded square, above the tab bar. */
@Composable
private fun BoxScope.AddMemoryButton(onClick: () -> Unit) {
    BigLoveButton(
        contentDescription = stringResource(R.string.memories_add),
        onClick = onClick,
        modifier =
            Modifier
                .align(Alignment.BottomEnd)
                .testTag(MEMORIES_ADD_TAG)
                .padding(
                    end = FloveTheme.spacing.screen,
                    bottom = FloveTabBarDefaults.floatingActionBottomPadding,
                ),
        pulse = false,
        icon = FloveIcons.Plus,
        shape = RoundedCornerShape(FloveTheme.radii.xl),
    )
}

/** A month heading that stays on top while its memories scroll (mockup `.month`). */
@Composable
private fun MonthHeader(heading: String) {
    val c = FloveTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.bg.copy(alpha = HEADER_ALPHA))
            .padding(horizontal = FloveTheme.spacing.screen, vertical = FloveTheme.spacing.s2),
    ) { FlovePill(heading, tone = FlovePillTone.Violet, icon = FloveIcons.Calendar) }
}

/**
 * One memory on the timeline: a dot on the rail and a card with the cover, the date and place, the title, and whose
 * sides are written (mockup `.mem`). A side of mine that is missing lights the card and the dot in rose.
 */
@Composable
private fun MemoryRow(
    memory: Memory,
    state: MemoriesUiState,
    onOpen: (String) -> Unit,
    last: Boolean,
) {
    val c = FloveTheme.colors
    val myId = state.myId
    val partnerId = state.partnerId
    val mineMissing =
        myId != null && memory.sideOf(myId) == null && partnerId != null && memory.sideOf(partnerId) != null
    val light = if (mineMissing) c.rose else c.violet2
    TimelineStop(light, Modifier.padding(horizontal = FloveTheme.spacing.screen), last = last) {
        FloveCard(
            modifier = Modifier.weight(1f).padding(vertical = FloveTheme.spacing.s2),
            accent = light,
            onClick = { onOpen(memory.id) },
            padding = FloveTheme.spacing.s3,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PhotoStack(memory.photos.size, Modifier.size(FloveTheme.sizes.memoryPhoto)) {
                    CoverPhoto(photo = memory.cover, urls = state.urls, contentDescription = memory.title)
                }
                Spacer(Modifier.width(FloveTheme.spacing.s4))
                MemoryText(memory, state, Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun MemoryText(
    memory: Memory,
    state: MemoriesUiState,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val day = MemoryFormat.monthDay(memory.happenedOn, LocalConfiguration.current.locales[0])
    val place = memory.placeName?.takeIf { it.isNotBlank() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
        Text(
            if (place != null) stringResource(R.string.memories_date_place, day, place) else day,
            style = FloveTheme.type.caption,
            color = c.text2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            memory.title,
            style = FloveTheme.type.cardTitle,
            color = c.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Box(Modifier.padding(top = FloveTheme.spacing.s1)) { SideStatus(memory, state) }
    }
}

/** A memory in the grid: its photos in rows of three, with its title and photo count under them (mockup `.grid3`). */
@Composable
private fun MemoryGridBlock(
    memory: Memory,
    state: MemoriesUiState,
    onOpen: (String) -> Unit,
) {
    val c = FloveTheme.colors
    val gap = FloveTheme.spacing.s1
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onOpen(memory.id) }
            .padding(horizontal = FloveTheme.spacing.screen, vertical = FloveTheme.spacing.s2),
    ) {
        if (memory.photos.isEmpty()) {
            CoverPhoto(
                photo = null,
                urls = state.urls,
                modifier = Modifier.fillMaxWidth().height(FloveTheme.sizes.memoryPhoto),
                shape = RoundedCornerShape(FloveTheme.radii.lg),
            )
        } else {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(FloveTheme.radii.lg)),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                memory.photos.chunked(GRID_COLUMNS).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEach { photo ->
                            CoverPhoto(photo = photo, urls = state.urls, modifier = Modifier.weight(1f).aspectRatio(1f))
                        }
                        repeat(GRID_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.memories_grid_caption, memory.title, photoCount(memory.photos.size)),
            style = FloveTheme.type.small,
            color = c.text2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = FloveTheme.spacing.s2),
        )
    }
}

private const val GRID_COLUMNS = 3

/** Test tag of the add button, so shell tests can check it clears the tab bar (review M11 H4). */
const val MEMORIES_ADD_TAG = "memories_add"

/** The month heading over the list (mockup `.month`: the page colour at 85%). */
private const val HEADER_ALPHA = 0.85f

/** Registers this tab's root destination with the app's Navigation 3 host. */
fun EntryProviderScope<NavKey>.memoriesEntry(
    onOpenMemory: (String) -> Unit,
    onAddMemory: () -> Unit,
    onOpenPremium: (PremiumFeature) -> Unit,
) {
    entry<MemoriesKey> { MemoriesRoute(onOpenMemory, onAddMemory, onOpenPremium) }
}
