package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.SongRow
import com.hypergrapher.flove.core.designsystem.SoundBars
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.music.ListenSong
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.playable
import com.hypergrapher.flove.core.ui.songs.LocalSongPicker
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.label
import com.hypergrapher.flove.core.ui.songs.titleText
import kotlinx.coroutines.flow.drop
import kotlinx.serialization.json.add

data class ListenQueueActions(
    val onBack: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onFill: () -> Unit = {},
    val onDrop: (String) -> Unit = {},
)

/** What plays now and after it (mockup `queue`). Both of us add songs, and both can take one off. */
@Composable
fun ListenQueueRoute(
    onBack: () -> Unit,
    viewModel: ListenViewModel = hiltViewModel(),
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(viewModel) { viewModel.stay() }
    ListenQueueContent(
        ui,
        ListenQueueActions(onBack, { adding = true }, viewModel::fill, viewModel::drop),
    )
    if (adding) {
        LocalSongPicker.current.Attach(
            onPick = {
                adding = false
                viewModel.add(PlayableSong(it.ref, it.name, it.by, it.track))
            },
            onDismiss = { adding = false },
        )
    }
}

@Composable
fun ListenQueueContent(
    ui: ListenUi,
    actions: ListenQueueActions,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val list = rememberLazyListState()
    val scrolled by remember { derivedStateOf { list.canScrollBackward } }
    val session = ui.session
    Column(modifier.fillMaxSize().background(c.bg)) {
        FloveTopBar(
            title = stringResource(R.string.listen_queue),
            subtitle = stringResource(R.string.listen_with, ui.people.partnerName),
            onBack = actions.onBack,
            scrolled = scrolled,
            actions = {
                if (session?.playing == true) SoundBars(Modifier.padding(end = spacing.s3), animate = animate)
            },
        )
        LazyColumn(
            Modifier.weight(1f),
            state = list,
            contentPadding = PaddingValues(start = spacing.screen, end = spacing.screen, bottom = spacing.s6),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            if (session == null || !session.joined) return@LazyColumn
            item(key = session.song.id) {
                QueueRow(ui, session.song, Modifier.animateItem(), line = stringResource(R.string.listen_playing_now))
            }
            item(
                key = "then",
            ) { SectionHeader(stringResource(R.string.listen_then), Modifier.padding(top = spacing.s2)) }
            if (session.queue.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.listen_empty),
                        Modifier.animateItem(),
                        style = FloveTheme.type.small,
                        color = c.text2,
                    )
                }
            }
            items(session.queue, key = { it.id }) { song ->
                QueueRow(ui, song, Modifier.animateItem(), onDrop = { actions.onDrop(song.id) })
            }
            item(key = "fill") {
                FloveButton(
                    stringResource(R.string.listen_fill),
                    actions.onFill,
                    Modifier.fillMaxWidth().animateItem(),
                    variant = FloveButtonVariant.Ghost,
                    leadingIcon = FloveIcons.Shuffle,
                    loading = ui.busy,
                )
            }
            ui.trouble?.let {
                item(key = "trouble") {
                    Text(stringResource(it.text()), style = FloveTheme.type.small, color = c.error)
                }
            }
        }
        FloveButton(
            stringResource(R.string.listen_add),
            actions.onAdd,
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = spacing.screen)
                .padding(top = spacing.s2, bottom = spacing.s4),
            size = FloveButtonSize.Large,
            leadingIcon = FloveIcons.Plus,
        )
    }
}

/** A song of the evening in the colour of whoever added it. */
@Composable
private fun QueueRow(
    ui: ListenUi,
    song: ListenSong,
    modifier: Modifier = Modifier,
    line: String? = null,
    onDrop: (() -> Unit)? = null,
) {
    val c = FloveTheme.colors
    val mine = song.addedBy == ui.people.myId
    val shown = song.playable
    val added =
        if (mine) {
            stringResource(R.string.listen_added_me)
        } else {
            stringResource(R.string.listen_added, ui.people.partnerName)
        }
    SongRow(
        shown.art,
        shown.titleText(),
        modifier,
        artist = shown.artist,
        source = line ?: shown.ref.service.label(),
        by = added.takeIf { line == null },
        face = { SongFace(ui.people, mine) },
        edge = if (mine) c.violet2 else c.rose,
        end = {
            if (onDrop != null) {
                FloveIconButton(
                    FloveIcons.X,
                    stringResource(R.string.listen_drop, shown.titleText()),
                    onDrop,
                    tint = c.text3,
                )
            }
        },
    )
}
