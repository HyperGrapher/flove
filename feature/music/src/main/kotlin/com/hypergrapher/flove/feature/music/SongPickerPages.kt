package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveSearchField
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.SongRow
import com.hypergrapher.flove.core.designsystem.SoundBars
import com.hypergrapher.flove.core.designsystem.Turntable
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.headerGlow
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.CurrentSong
import com.hypergrapher.flove.core.model.music.FoundSong
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.Plays
import com.hypergrapher.flove.core.model.music.RecentSong
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongRules
import com.hypergrapher.flove.core.model.music.SongSearchState
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.PlaySongButton
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.canStart
import com.hypergrapher.flove.core.ui.songs.clockText
import com.hypergrapher.flove.core.ui.songs.label
import com.hypergrapher.flove.core.ui.songs.shortDayText
import com.hypergrapher.flove.core.ui.songs.songArt
import com.hypergrapher.flove.core.ui.songs.timeText
import com.hypergrapher.flove.core.ui.songs.titleText
import com.hypergrapher.flove.core.ui.songs.unnamed
import kotlinx.coroutines.android.awaitFrame
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class PickerActions(
    val onBack: () -> Unit = {},
    val onGo: (PickerStep) -> Unit = {},
    val onType: (String) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onMore: () -> Unit = {},
    val onYouTube: () -> Unit = {},
    val onFilterOurs: (String) -> Unit = {},
    val onFound: (FoundSong) -> Unit = {},
    val onOurs: (Song) -> Unit = {},
    val onCurrent: (CurrentSong) -> Unit = {},
    val onLink: (String) -> Unit = {},
    val onName: (String, String) -> Unit = { _, _ -> },
)

private const val WAITING_ROWS = 4
private const val WAITING_ALPHA = 0.5f
private val WAITING_TITLE = listOf(0.6f, 0.75f)
private val WAITING_ARTIST = listOf(0.4f, 0.3f)
private const val OLD_ALPHA = 0.55f

/** The current song on top, then the ways to another one. */
@Composable
fun PickerMenu(
    state: SongPickerUi,
    actions: PickerActions,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        SheetTitle(stringResource(R.string.pick_title), stringResource(R.string.pick_text), Modifier.weight(1f))
        Turntable(size = FloveTheme.sizes.songCoverCard)
    }
    state.current?.let { song ->
        SongRow(
            songArt(song.ref, null),
            song.title,
            artist = song.artist,
            source = stringResource(R.string.pick_playing_now),
            edge = ActivityType.Music.color,
            onClick = { actions.onCurrent(song) },
            end = { SoundBars() },
        )
    }
    val green = ActivityType.Music.color
    ListGroup {
        if (state.recent.isNotEmpty()) {
            ListRow(
                stringResource(R.string.pick_recent),
                icon = FloveIcons.History,
                tint = green,
                subtitle = stringResource(R.string.pick_recent_text),
                onClick = { actions.onGo(PickerStep.Recent) },
            )
        }
        if (state.canSearch) {
            ListRow(
                stringResource(R.string.pick_search),
                icon = FloveIcons.Search,
                tint = green,
                subtitle =
                    stringResource(
                        if (state.canSearchYouTube) R.string.pick_search_both else R.string.pick_search_spotify,
                    ),
                onClick = { actions.onGo(PickerStep.Search) },
            )
        }
        if (state.oursCount > 0) {
            ListRow(
                stringResource(R.string.songs_title),
                icon = FloveIcons.ListMusic,
                tint = green,
                subtitle = pluralStringResource(R.plurals.songs_count, state.oursCount, state.oursCount),
                onClick = { actions.onGo(PickerStep.Ours) },
            )
        }
        ListRow(
            stringResource(R.string.pick_link),
            icon = FloveIcons.Link,
            tint = green,
            subtitle = stringResource(R.string.pick_link_text),
            divider = false,
            onClick = { actions.onGo(PickerStep.Link) },
        )
    }
}

/** A pasted link, and the name of a song that nobody knows. */
@Composable
fun PasteSong(
    state: SongPickerUi,
    actions: PickerActions,
    modifier: Modifier = Modifier,
) = Column(
    modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4),
) {
    val unnamed = state.unnamed
    if (unnamed == null) {
        SheetTitle(stringResource(R.string.pick_link), stringResource(R.string.pick_link_help))
        PasteLink(actions.onLink)
        state.linkError?.let {
            Text(
                stringResource(
                    if (it == LinkError.NoSong) R.string.share_bad_body else R.string.songs_error_offline,
                ),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.error,
            )
        }
        if (state.taking != null) SoundBars()
    } else {
        var title by rememberSaveable { mutableStateOf("") }
        var artist by rememberSaveable { mutableStateOf("") }
        SheetTitle(unnamed.service.unnamed(), stringResource(R.string.pick_name_text))
        FloveTextField(
            title,
            { title = it.take(SongRules.TITLE_MAX) },
            stringResource(R.string.share_field_title),
            keyboardOptions = NameKeyboard,
        )
        FloveTextField(
            artist,
            { artist = it.take(SongRules.TITLE_MAX) },
            stringResource(R.string.share_field_artist),
            keyboardOptions = NameKeyboard,
        )
        FloveButton(
            stringResource(R.string.pick_take),
            { actions.onName(title, artist) },
            Modifier.fillMaxWidth(),
            enabled = title.isNotBlank(),
        )
    }
}

/** A page with a search field on top; the keyboard comes with it when [focus] is set. */
@Composable
private fun SearchPage(
    title: String,
    hint: String,
    query: String,
    onQuery: (String) -> Unit,
    onBack: () -> Unit,
    focus: Boolean,
    onEnd: () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val list = rememberLazyListState()
    val scrolled by remember { derivedStateOf { list.canScrollBackward } }
    val nearEnd by remember {
        derivedStateOf {
            val last =
                list.layoutInfo.visibleItemsInfo
                    .lastOrNull()
                    ?.index ?: 0
            last >= list.layoutInfo.totalItemsCount - 2
        }
    }
    LaunchedEffect(nearEnd, query) { if (nearEnd) onEnd() }
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val still = LocalInspectionMode.current
    LaunchedEffect(Unit) {
        if (focus && !still) {
            awaitFrame()
            runCatching { field.requestFocus() }
        }
    }
    // the list is what matters once somebody scrolls it
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) keyboard?.hide() }
    Column(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            .headerGlow(ActivityType.Music.color, c.violet) {
                if (list.firstVisibleItemIndex > 0) Int.MAX_VALUE else list.firstVisibleItemScrollOffset
            }.imePadding(),
    ) {
        FloveTopBar(title, onBack = onBack, scrolled = scrolled)
        FloveSearchField(
            query,
            onQuery,
            hint,
            stringResource(R.string.search_clear),
            Modifier.padding(horizontal = spacing.s4).padding(bottom = spacing.s2).focusRequester(field),
            onSearch = { keyboard?.hide() },
        )
        LazyColumn(
            Modifier.weight(1f).navigationBarsPadding(),
            state = list,
            contentPadding = PaddingValues(horizontal = spacing.screen, vertical = spacing.s2),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
            content = content,
        )
    }
}

/** Spotify's songs while typing, YouTube Music's one tap further (mockups `search…`). */
@Composable
fun FindSong(
    state: SongPickerUi,
    actions: PickerActions,
) {
    val short = state.query.trim().length < SongRules.SEARCH_FROM
    SearchPage(
        stringResource(R.string.search_title),
        stringResource(R.string.search_hint),
        state.query,
        actions.onType,
        actions.onBack,
        // the last plays are the quicker way, so they are not hidden behind the keyboard
        focus = state.recent.isEmpty(),
        onEnd = actions.onMore,
    ) {
        val spotify = state.spotify
        when {
            short && state.recent.isNotEmpty() -> {
                item(key = "recent") { SectionHeader(stringResource(R.string.pick_recent)) }
                recentRows(state.recent, state, actions)
            }

            short -> {
                item(key = "hint") { SearchHint() }
            }

            spotify.answer == null -> {
                items(WAITING_ROWS, key = { "waiting$it" }) { WaitingRow(it) }
            }

            else -> {
                if (spotify.answer.state != SongSearchState.Ok) {
                    item(key = "failed") { SearchFailed(actions.onRetry) }
                }
                foundRows(spotify.results, state, actions, old = spotify.loading)
                state.youtube?.let { foundRows(it.results, state, actions, old = false) }
                if (state.nothing) item(key = "nothing") { NothingFound(state.query.trim()) }
                if (!spotify.loading) item(key = "youtube") { YouTubePart(state, actions.onYouTube) }
            }
        }
    }
}

private fun LazyListScope.foundRows(
    results: List<FoundSong>,
    state: SongPickerUi,
    actions: PickerActions,
    old: Boolean,
) = itemsIndexed(results, key = { _, song -> song.ref.url }) { i, song ->
    FoundRow(
        song,
        taking = state.taking == song.ref,
        onClick = { actions.onFound(song) },
        // the answers of the last word stand back until the new ones are there
        modifier = Modifier.animateItem().cardIn(i).alpha(if (old) OLD_ALPHA else 1f),
    )
}

@Composable
private fun FoundRow(
    song: FoundSong,
    taking: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playback = LocalSongPlayer.current.playback
    val length = song.track.durationMs?.let(::timeText)
    val service = song.ref.service.label()
    val plays = playback.canStart(song) && song.spotifyRef != null
    SongRow(
        song.art,
        song.titleText(),
        modifier,
        artist = song.artist,
        source = if (plays && length != null) stringResource(R.string.songs_by, service, length) else service,
        edge = if (playback.isPlaying(song)) ActivityType.Music.color else null,
        onClick = onClick,
        end = {
            when {
                taking -> SoundBars()
                plays -> PlaySongButton(PlayableSong(song.ref, track = song.track))
                length != null -> Text(length, style = FloveTheme.type.caption, color = FloveTheme.colors.text2)
            }
        },
    )
}

/** Before the first letters: what this is, with the record turning. */
@Composable
private fun SearchHint() =
    Column(
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s8),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        Turntable(size = FloveTheme.sizes.sceneEmpty)
        Text(
            stringResource(R.string.search_start),
            style = FloveTheme.type.body,
            color = FloveTheme.colors.text2,
            textAlign = TextAlign.Center,
        )
    }

/** The place of a song that is on its way. */
@Composable
private fun WaitingRow(index: Int) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.sm)
    FloveCard(Modifier.fillMaxWidth().cardIn(index).alpha(WAITING_ALPHA)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            Box(Modifier.size(FloveTheme.spacing.s10).background(c.line2, shape), contentAlignment = Alignment.Center) {
                SoundBars(color = c.text3)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
                val spacing = FloveTheme.spacing
                listOf(spacing.s3 to WAITING_TITLE, spacing.s2 to WAITING_ARTIST).forEach { (height, widths) ->
                    Box(Modifier.fillMaxWidth(widths[index % widths.size]).height(height).background(c.line2, shape))
                }
            }
        }
    }
}

@Composable
private fun SearchFailed(onRetry: () -> Unit) =
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        Text(
            stringResource(R.string.search_failed),
            style = FloveTheme.type.body,
            color = FloveTheme.colors.text2,
            textAlign = TextAlign.Center,
        )
        FloveButton(
            stringResource(R.string.share_retry),
            onRetry,
            variant = FloveButtonVariant.Tonal,
            leadingIcon = FloveIcons.RefreshCw,
        )
    }

@Composable
private fun NothingFound(query: String) =
    EmptyState(
        stringResource(R.string.search_nothing_title),
        stringResource(R.string.search_nothing, query),
        image = { Turntable(size = FloveTheme.sizes.sceneCard, animate = false) },
    )

/** The second search, its wait, and its end for today in the reader's own time. */
@Composable
private fun YouTubePart(
    state: SongPickerUi,
    onSearch: () -> Unit,
) {
    val c = FloveTheme.colors
    val part = state.youtube
    val back = part?.answer?.backAt
    when {
        !state.canSearchYouTube && part == null -> {
            Unit
        }

        part?.answer?.state == SongSearchState.UsedUp -> {
            FloveCard(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
                    Icon(
                        FloveIcons.Clock,
                        null,
                        Modifier.size(FloveTheme.spacing.s5),
                        tint = ActivityType.Music.color,
                    )
                    Text(
                        if (back != null) {
                            stringResource(R.string.search_used_up, clockText(back))
                        } else {
                            stringResource(R.string.search_used_up_later)
                        },
                        style = FloveTheme.type.small,
                        color = c.text2,
                    )
                }
            }
        }

        part == null || part.loading || part.answer?.state == SongSearchState.Unavailable -> {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                FloveButton(
                    stringResource(
                        if (part == null || part.loading) R.string.search_youtube else R.string.search_youtube_again,
                    ),
                    onSearch,
                    variant = FloveButtonVariant.Ghost,
                    size = FloveButtonSize.Small,
                    leadingIcon = FloveIcons.Search,
                    loading = part?.loading == true,
                )
            }
        }
    }
}

/** Our songs with a filter. */
@Composable
fun PickFromOurs(
    state: SongPickerUi,
    actions: PickerActions,
) = SearchPage(
    stringResource(R.string.songs_title),
    stringResource(R.string.search_ours_hint),
    state.oursQuery,
    actions.onFilterOurs,
    actions.onBack,
    focus = false,
) {
    itemsIndexed(state.ours, key = { _, song -> song.id }) { i, song ->
        SongRow(
            song.art,
            song.titleText(),
            Modifier.animateItem().cardIn(i),
            artist = song.artist,
            source = song.ref.service.label(),
            onClick = { actions.onOurs(song) },
        )
    }
    if (state.ours.isEmpty()) item(key = "nothing") { NothingFound(state.oursQuery.trim()) }
}

/** My last plays, each song once (mockup `recent`). */
@Composable
fun PickFromRecent(
    state: SongPickerUi,
    actions: PickerActions,
) {
    val shown = state.recent.filter { row -> row.song.fits(state.oursQuery) }
    SearchPage(
        stringResource(R.string.pick_recent),
        stringResource(R.string.search_hint),
        state.oursQuery,
        actions.onFilterOurs,
        actions.onBack,
        focus = false,
    ) {
        recentRows(shown, state, actions)
        if (shown.isEmpty()) item(key = "nothing") { NothingFound(state.oursQuery.trim()) }
    }
}

private fun LazyListScope.recentRows(
    rows: List<RecentSong>,
    state: SongPickerUi,
    actions: PickerActions,
) = itemsIndexed(rows, key = { _, row -> "recent ${row.song.ref.id}" }) { i, row ->
    SongRow(
        row.song.art,
        row.song.titleText(),
        Modifier.animateItem().cardIn(i),
        artist = row.song.artist,
        source = playsText(row, state.now),
        onClick = { actions.onFound(row.song) },
        end = { if (state.taking == row.song.ref) SoundBars() },
    )
}

@Composable
private fun playsText(
    row: RecentSong,
    now: Instant,
): String =
    when (val plays = row.plays(now, ZoneId.systemDefault())) {
        is Plays.Today -> {
            if (plays.count == 2) {
                stringResource(R.string.pick_twice_today)
            } else {
                stringResource(R.string.pick_times_today, plays.count)
            }
        }

        is Plays.Week -> {
            if (plays.count == 2) {
                stringResource(R.string.pick_twice_week)
            } else {
                stringResource(R.string.pick_times_week, plays.count)
            }
        }

        is Plays.Once -> {
            playedOn(plays.day, now.atZone(ZoneId.systemDefault()).toLocalDate())
        }
    }

/** "Today", "Yesterday", "Monday", and after a week the date. */
@Composable
private fun playedOn(
    day: LocalDate,
    today: LocalDate,
): String {
    val locale = LocalConfiguration.current.locales[0]
    return when (ChronoUnit.DAYS.between(day, today)) {
        0L -> stringResource(R.string.pick_today)
        1L -> stringResource(R.string.pick_yesterday)
        in 2L..WEEKDAYS -> DateTimeFormatter.ofPattern("EEEE", locale).format(day)
        else -> shortDayText(day)
    }
}

private const val WEEKDAYS = 6L
