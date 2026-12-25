package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.SongApps

/** Where the song cards on Home lead. */
data class HomeSongsRoutes(
    val onOpenSongs: () -> Unit = {},
    val onOpenSong: (String) -> Unit = {},
    /** The share sheet without a song; `moment` when it is for the Song of the moment. */
    val onPick: (moment: Boolean) -> Unit = {},
    /** "Thinking of you", said with a song. */
    val onHeart: () -> Unit = {},
    /** The switch for what my partner sees. */
    val onSharing: () -> Unit = {},
)

/** What the two cards do. */
data class HomeSongsActions(
    val onOpenSongs: () -> Unit = {},
    val onOpenSong: (String) -> Unit = {},
    val onPickToday: () -> Unit = {},
    val onReact: (SongReaction?) -> Unit = {},
    val onAddCurrent: () -> Unit = {},
    val onUndo: () -> Unit = {},
    val onPickMoment: () -> Unit = {},
    val onKeep: () -> Unit = {},
    val onMine: () -> Unit = {},
    val onHeart: () -> Unit = {},
    val onSharing: () -> Unit = {},
)

/** Today's song and Song of the moment with their view model and sheets, for Home. */
@Composable
fun HomeSongs(
    routes: HomeSongsRoutes,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeSongsViewModel = hiltViewModel(),
) {
    val shown by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    var editing by rememberSaveable { mutableStateOf(false) }
    val kept = stringResource(R.string.moment_kept)
    val state = shown ?: return
    val player = LocalSongPlayer.current
    HomeSongsContent(
        state,
        HomeSongsActions(
            onOpenSongs = routes.onOpenSongs,
            onOpenSong = routes.onOpenSong,
            onPickToday = { routes.onPick(false) },
            onReact = viewModel::react,
            onAddCurrent = {
                // the first tap offers the connection, so nobody has to find the settings
                if (state.current?.playing != true && player.playback.way == PlayWay.Connect) {
                    player.actions.onOfferConnect { routes.onPick(true) }
                } else {
                    viewModel.addCurrent()
                }
            },
            onUndo = viewModel::undo,
            onPickMoment = { routes.onPick(true) },
            onKeep = { viewModel.keep { onMessage(kept) } },
            onMine = { editing = true },
            onHeart = routes.onHeart,
            onSharing = routes.onSharing,
        ),
        modifier,
    )
    MomentSheets(
        state,
        editing = editing,
        onCloseEditing = { editing = false },
        onPick = {
            editing = false
            viewModel.closeHint()
            routes.onPick(true)
        },
        viewModel = viewModel,
    )
}

@Composable
private fun MomentSheets(
    state: HomeSongsUi,
    editing: Boolean,
    onCloseEditing: () -> Unit,
    onPick: () -> Unit,
    viewModel: HomeSongsViewModel,
) {
    val context = LocalContext.current
    val teal = FloveTheme.colors.teal
    val hint = state.hint
    // Spotify said something while the sheet explained how to make it talk: nothing left to explain
    val explained = hint == SpotifyHint.Setup && state.current?.playing == true
    if (hint != null && !explained) {
        FloveBottomSheet(onDismiss = viewModel::closeHint, accent = teal) {
            val actions =
                SpotifyHintActions(
                    onAddAnyway = viewModel::addAnyway,
                    onOpenSpotify = {
                        viewModel.closeHint()
                        SongApps.launch(context, SongService.Spotify)
                    },
                    onPick = onPick,
                )
            when (hint) {
                SpotifyHint.Quiet -> SpotifyQuiet(state, actions)
                SpotifyHint.Setup -> SpotifySetup(actions)
            }
        }
    }
    val mine = state.myMoment
    if (editing && mine != null) {
        FloveBottomSheet(onDismiss = onCloseEditing, accent = teal) {
            MyMoment(
                state,
                mine,
                onSave = { viewModel.setLine(it, onCloseEditing) },
                onPick = onPick,
                onTakeOff = { viewModel.takeOff(onCloseEditing) },
            )
        }
    }
}

/** The two cards, one below the other. */
@Composable
fun HomeSongsContent(
    state: HomeSongsUi,
    actions: HomeSongsActions,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) = Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
    TodaySongCard(state, actions, animate = animate)
    MomentCard(state, actions, animate = animate)
}
