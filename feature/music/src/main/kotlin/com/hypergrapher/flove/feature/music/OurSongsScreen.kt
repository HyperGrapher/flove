package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.SongCoverBox
import com.hypergrapher.flove.core.designsystem.SongRow
import com.hypergrapher.flove.core.designsystem.Turntable
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.headerGlow
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.OurPlaylist
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.playable
import com.hypergrapher.flove.core.ui.songs.HumButton
import com.hypergrapher.flove.core.ui.songs.LocalSongBook
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.MomentSongCard
import com.hypergrapher.flove.core.ui.songs.PlaySongButton
import com.hypergrapher.flove.core.ui.songs.SongApps
import com.hypergrapher.flove.core.ui.songs.SongMiniPlayer
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.canStart
import com.hypergrapher.flove.core.ui.songs.dayText
import com.hypergrapher.flove.core.ui.songs.label
import com.hypergrapher.flove.core.ui.songs.titleText
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val COVERS_PER_ROW = 3

data class OurSongsActions(
    val onBack: () -> Unit = {},
    val onOpen: (Song) -> Unit = {},
    val onAdd: () -> Unit = {},
    val onHum: () -> Unit = {},
    /** Plays the voice of a kept hum. */
    val onListen: (Song) -> Unit = {},
    val onFilter: (SongFilter) -> Unit = {},
    val onSwitchView: () -> Unit = {},
    /** The song in the mini player: its page, when it is one of ours. */
    val onOpenPlaying: (String?) -> Unit = {},
    val onOpenCommon: () -> Unit = {},
    val onOpenPlaylist: (OurPlaylist) -> Unit = {},
)

/** Every song we shared, by month (docs/design/14-music.md 5.3). */
@Composable
fun OurSongsRoute(
    onBack: () -> Unit,
    onOpenSong: (String) -> Unit,
    onAddSong: () -> Unit,
    onHum: () -> Unit,
    onOpenCommon: () -> Unit,
    viewModel: OurSongsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onStop() }
    OurSongsContent(
        state,
        OurSongsActions(
            onBack = onBack,
            onOpen = { onOpenSong(it.id) },
            onAdd = onAddSong,
            onHum = onHum,
            onListen = viewModel::listen,
            onFilter = viewModel::show,
            onSwitchView = viewModel::switchView,
            onOpenPlaying = { if (it != null) onOpenSong(it) },
            onOpenCommon = onOpenCommon,
            onOpenPlaylist = { SongApps.openPlaylist(context, it.url) },
        ),
    )
}

@Composable
fun OurSongsContent(
    state: OurSongsUi,
    actions: OurSongsActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val list = rememberLazyListState()
    val scrolled by remember { derivedStateOf { list.canScrollBackward } }
    val ourSong = LocalSongBook.current.ourSong
    Column(
        modifier
            .fillMaxSize()
            .background(colors.bg)
            .headerGlow(colors.violet, ActivityType.Music.color) {
                if (list.firstVisibleItemIndex > 0) Int.MAX_VALUE else list.firstVisibleItemScrollOffset
            },
    ) {
        FloveTopBar(
            title = "",
            onBack = actions.onBack,
            scrolled = scrolled,
            actions = {
                if (!state.empty) {
                    FloveIconButton(
                        if (state.asCovers) FloveIcons.List else FloveIcons.LayoutGrid,
                        stringResource(if (state.asCovers) R.string.songs_as_list_cd else R.string.songs_as_covers_cd),
                        actions.onSwitchView,
                    )
                }
            },
        )
        LazyColumn(
            Modifier.weight(1f),
            state = list,
            contentPadding = PaddingValues(start = spacing.screen, end = spacing.screen, bottom = spacing.s5),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            when {
                state.count > 0 -> {
                    item(key = "head") { SongsHead(state, actions) }
                    state.common?.let {
                        item(key = "common") { CommonSongsCard(it, state.people, actions.onOpenCommon) }
                    }
                    if (ourSong != null) item(key = "ours") { OurSongOnTop(ourSong, actions.onOpen) }
                    if (state.months.isEmpty()) item(key = "none") { NoneOfThese(state) }
                    songMonths(state, actions)
                }

                state.empty -> {
                    item(key = "empty") { NoSongs(state.people.partnerName) }
                }

                state.offline -> {
                    item(key = "offline") {
                        Text(
                            stringResource(R.string.songs_error_offline),
                            style = FloveTheme.type.body,
                            color = colors.text2,
                        )
                    }
                }
            }
        }
        if (LocalSongPlayer.current.playback.barVisible) {
            SongMiniPlayer(
                actions.onOpenPlaying,
                Modifier.padding(horizontal = spacing.s3).padding(bottom = spacing.s3),
            )
        }
        AddOrHum(actions)
    }
}

@Composable
private fun AddOrHum(actions: OurSongsActions) =
    Row(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = FloveTheme.spacing.screen)
            .padding(bottom = FloveTheme.spacing.s5),
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        FloveButton(
            stringResource(R.string.songs_add),
            actions.onAdd,
            Modifier.weight(1f),
            size = FloveButtonSize.Large,
            leadingIcon = FloveIcons.Music,
        )
        FloveButton(
            stringResource(R.string.songs_hum),
            actions.onHum,
            size = FloveButtonSize.Large,
            variant = FloveButtonVariant.Tonal,
            leadingIcon = FloveIcons.Mic,
        )
    }

@Composable
private fun OurSongOnTop(
    song: Song,
    onOpen: (Song) -> Unit,
) = MomentSongCard(
    stringResource(R.string.our_song_heading),
    song,
    Modifier.fillMaxWidth(),
    onClick = { onOpen(song) },
)

@Composable
private fun SongsHead(
    state: OurSongsUi,
    actions: OurSongsActions,
) {
    val c = FloveTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.songs_title), style = FloveTheme.type.hero, color = c.text)
                state.since?.let { since ->
                    Text(
                        pluralStringResource(
                            R.plurals.songs_since,
                            state.count,
                            state.count,
                            monthText(since, YearMonth.from(state.now.atZone(ZoneId.systemDefault()))),
                        ),
                        style = FloveTheme.type.small,
                        color = c.text2,
                    )
                }
            }
            Turntable(size = FloveTheme.sizes.sceneCard)
        }
        PlayAll(state, actions.onOpenPlaylist)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        ) {
            SongFilter.entries.filter { it != SongFilter.Hums || state.hasHums }.forEach { filter ->
                FloveChip(filter.text(state.people.partnerName), filter == state.filter, { actions.onFilter(filter) })
            }
        }
    }
}

/** Starts what the chips leave, in order or shuffled. It says when Spotify doesn't have some of the songs. */
@Composable
private fun PlayAll(
    state: OurSongsUi,
    onOpenPlaylist: (OurPlaylist) -> Unit,
) {
    val player = LocalSongPlayer.current
    // hums play from Flove, one at a time
    val all = state.months.flatMap { it.second }.filter { it.ref.service != SongService.Hum }
    val able = all.map { it.playable() }.filter { player.playback.canStart(it) && it.spotifyRef != null }
    if (able.size < 2) {
        // without Premium the playlist is the way to hear them all
        val playlist = state.playlist ?: return
        FloveButton(
            stringResource(R.string.songs_play_playlist),
            { onOpenPlaylist(playlist) },
            Modifier.fillMaxWidth(),
            leadingIcon = FloveIcons.ExternalLink,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
            FloveButton(
                stringResource(R.string.songs_play_all),
                { player.actions.onPlayAll(able) },
                Modifier.weight(1f),
                leadingIcon = FloveIcons.Play,
                loading = player.starting != null,
            )
            FloveButton(
                stringResource(R.string.songs_shuffle),
                { player.actions.onPlayAll(able.shuffled()) },
                Modifier.weight(1f),
                variant = FloveButtonVariant.Tonal,
                leadingIcon = FloveIcons.Shuffle,
                enabled = player.starting == null,
            )
        }
        val listen = LocalListen.current
        FloveButton(
            stringResource(R.string.listen_ours),
            { able.random().let { listen.onInvite(it, 0, true) } },
            Modifier.fillMaxWidth(),
            variant = FloveButtonVariant.Ghost,
            leadingIcon = FloveIcons.Headphones,
            loading = listen.ui.busy,
        )
        if (able.size < all.size) {
            Text(
                stringResource(R.string.songs_play_some, able.size, all.size),
                style = FloveTheme.type.caption,
                color = FloveTheme.colors.text3,
            )
        }
    }
}

@Composable
private fun SongFilter.text(partner: String): String =
    when (this) {
        SongFilter.All -> stringResource(R.string.songs_filter_all)
        SongFilter.Partner -> stringResource(R.string.songs_filter_partner, partner)
        SongFilter.Me -> stringResource(R.string.songs_filter_me)
        SongFilter.Hums -> stringResource(R.string.songs_filter_hums)
    }

/** The month's name, with its year when that isn't the current one. */
@Composable
private fun monthText(
    month: YearMonth,
    current: YearMonth,
): String {
    val locale = LocalConfiguration.current.locales[0]
    return DateTimeFormatter.ofPattern(if (month.year == current.year) "LLLL" else "LLLL yyyy", locale).format(month)
}

@Composable
private fun NoneOfThese(state: OurSongsUi) =
    Text(
        when (state.filter) {
            SongFilter.Partner -> stringResource(R.string.songs_none_partner, state.people.partnerName)
            SongFilter.Hums -> stringResource(R.string.songs_none_hums)
            else -> stringResource(R.string.songs_none_me)
        },
        style = FloveTheme.type.body,
        color = FloveTheme.colors.text2,
        modifier = Modifier.padding(top = FloveTheme.spacing.s4),
    )

private fun LazyListScope.songMonths(
    state: OurSongsUi,
    actions: OurSongsActions,
) = state.months.forEach { (month, songs) ->
    item(key = month.toString()) {
        Text(
            monthText(month, YearMonth.from(state.now.atZone(ZoneId.systemDefault()))),
            style = FloveTheme.type.section,
            color = FloveTheme.colors.text,
            modifier = Modifier.padding(top = FloveTheme.spacing.s3),
        )
    }
    if (state.asCovers) {
        items(songs.chunked(COVERS_PER_ROW), key = { it.first().id }) { row -> CoverRow(state, row, actions.onOpen) }
    } else {
        items(songs, key = { it.id }) { song -> ListedSong(state, song, actions) }
    }
}

@Composable
private fun ListedSong(
    state: OurSongsUi,
    song: Song,
    actions: OurSongsActions,
) {
    val mine = song.sharedBy == state.people.myId
    val service = song.ref.service.label()
    val reactions = song.reactions.size
    val playback = LocalSongPlayer.current.playback
    SongRow(
        song.art,
        song.titleText(),
        artist = song.artist,
        source =
            when {
                playback.isPlaying(song) -> stringResource(R.string.songs_playing_now)
                reactions == 0 -> service
                else -> pluralStringResource(R.plurals.songs_reactions, reactions, service, reactions)
            },
        by = byLine(state.people, mine, dayText(song.createdAt, state.now)),
        face = { SongFace(state.people, mine) },
        edge = if (mine) FloveTheme.colors.violet2 else FloveTheme.colors.rose,
        onClick = { actions.onOpen(song) },
        end =
            when {
                song.hum != null -> ({ HumButton(state.humming.of(song.id), { actions.onListen(song) }) })
                playback.canStart(song) -> ({ PlaySongButton(song.playable()) })
                else -> null
            },
    )
}

@Composable
private fun CoverRow(
    state: OurSongsUi,
    songs: List<Song>,
    onOpen: (Song) -> Unit,
) = Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
    songs.forEach { song ->
        val mine = song.sharedBy == state.people.myId
        val title = song.titleText()
        val spoken = "$title, " + byLine(state.people, mine, dayText(song.createdAt, state.now))
        Column(
            Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) { contentDescription = spoken }
                .clickable(role = Role.Button) { onOpen(song) },
        ) {
            Box {
                SongCoverBox(song.art, Modifier.fillMaxWidth().aspectRatio(1f), FloveTheme.radii.lg)
                SongFace(state.people, mine, Modifier.padding(FloveTheme.spacing.s2))
            }
            Text(
                title,
                style = FloveTheme.type.small.copy(fontWeight = FontWeight.Bold),
                color = FloveTheme.colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = FloveTheme.spacing.s2),
            )
        }
    }
    repeat(COVERS_PER_ROW - songs.size) { Box(Modifier.weight(1f)) }
}

@Composable
private fun NoSongs(partner: String) =
    EmptyState(
        title = stringResource(R.string.songs_empty_title),
        body = stringResource(R.string.songs_empty_body, partner),
        image = { Turntable(size = FloveTheme.sizes.songScene) },
    )
