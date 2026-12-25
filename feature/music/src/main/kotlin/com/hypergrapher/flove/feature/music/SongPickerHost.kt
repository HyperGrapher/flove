package com.hypergrapher.flove.feature.music

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.ChosenSong
import com.hypergrapher.flove.core.ui.songs.SongPicker

private const val SLIDE_PART = 8

/** Somebody waits for a song. */
private data class PickRequest(
    val first: PickerStep,
    val onPick: (ChosenSong) -> Unit,
    val onDismiss: () -> Unit,
)

/** The picker of the app: a screen composes [Attach] or [Find], and the host shows the pages above all of them. */
internal class HostedSongPicker : SongPicker {
    private var request by mutableStateOf<PickRequest?>(null)
    override var canSearch by mutableStateOf(false)

    @Composable
    override fun Attach(
        onPick: (ChosenSong) -> Unit,
        onDismiss: () -> Unit,
    ) = Ask(PickerStep.Menu, onPick, onDismiss)

    @Composable
    override fun Find(
        onPick: (ChosenSong) -> Unit,
        onDismiss: () -> Unit,
    ) = Ask(PickerStep.Search, onPick, onDismiss)

    @Composable
    private fun Ask(
        first: PickerStep,
        onPick: (ChosenSong) -> Unit,
        onDismiss: () -> Unit,
    ) {
        val pick by rememberUpdatedState(onPick)
        val dismiss by rememberUpdatedState(onDismiss)
        DisposableEffect(first) {
            val mine = PickRequest(first, { pick(it) }, { dismiss() })
            request = mine
            onDispose { if (request === mine) request = null }
        }
    }

    @Composable
    fun Pages(viewModel: SongPickerViewModel = hiltViewModel()) {
        val state by viewModel.state.collectAsStateWithLifecycle()
        val asked = request
        LaunchedEffect(state.canSearch) { canSearch = state.canSearch }
        LaunchedEffect(asked) { if (asked != null) viewModel.start(asked.first) }
        val back = {
            if (asked?.first == PickerStep.Menu) viewModel.go(PickerStep.Menu) else asked?.onDismiss?.invoke()
        }
        val actions =
            remember(viewModel, asked) {
                PickerActions(
                    onBack = { back() },
                    onGo = viewModel::go,
                    onType = viewModel::type,
                    onRetry = viewModel::retry,
                    onMore = viewModel::showMore,
                    onYouTube = viewModel::searchYouTube,
                    onFilterOurs = viewModel::filterOurs,
                    onFound = { song -> asked?.let { viewModel.choose(song, it.onPick) } },
                    onOurs = { song -> asked?.let { viewModel.chooseOurs(song, it.onPick) } },
                    onCurrent = { song -> asked?.let { viewModel.chooseCurrent(song, it.onPick) } },
                    onLink = { text -> asked?.let { viewModel.openLink(text, it.onPick) } },
                    onName = { title, artist -> asked?.let { viewModel.nameLink(title, artist, it.onPick) } },
                )
            }
        val page = state.step != PickerStep.Menu && state.step != PickerStep.Link
        AnimatedVisibility(
            asked != null && page,
            enter = fadeIn() + slideInVertically { it / SLIDE_PART },
            exit = fadeOut() + slideOutVertically { it / SLIDE_PART },
        ) {
            BackHandler { back() }
            when (state.step) {
                PickerStep.Ours -> PickFromOurs(state, actions)
                PickerStep.Recent -> PickFromRecent(state, actions)
                else -> FindSong(state, actions)
            }
        }
        if (asked != null && !page) {
            FloveBottomSheet(onDismiss = asked.onDismiss, accent = ActivityType.Music.color) {
                if (state.step == PickerStep.Link) PasteSong(state, actions) else PickerMenu(state, actions)
            }
        }
    }
}
