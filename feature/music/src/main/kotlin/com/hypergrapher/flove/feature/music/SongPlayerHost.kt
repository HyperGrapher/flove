package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Turntable
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.Playback
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyProblem
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.SongApps
import com.hypergrapher.flove.core.ui.songs.SongPlayer
import com.hypergrapher.flove.core.ui.songs.SongPlayerActions

/** Gives every screen inside [content] the player, and shows its sheets over them. */
@Composable
fun SongPlayerHost(
    viewModel: SongPlayerViewModel = hiltViewModel(),
    content: @Composable () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // what the screen that offered the connection does instead
    var instead by remember { mutableStateOf<(() -> Unit)?>(null) }
    val actions =
        remember(viewModel) {
            SongPlayerActions(
                onPlay = viewModel::play,
                onPlayAll = viewModel::playAll,
                onToggle = viewModel::toggle,
                onSeek = viewModel::seekTo,
                onNext = viewModel::next,
                onPrevious = viewModel::previous,
                onCloseBar = viewModel::closeBar,
                onOfferConnect = {
                    instead = it
                    viewModel.offerConnect(hasInstead = it != null)
                },
                onSwitch = viewModel::switch,
            )
        }
    val player = SongPlayer(state.playback.withProblem(state), state.starting, state.connecting, actions)
    CompositionLocalProvider(LocalSongPlayer provides player, content = content)
    PlayerSheets(state, viewModel, onInstead = {
        viewModel.closeSheet()
        instead?.invoke()
    })
}

/** The switch in Settings shows why connecting failed, until the next try. */
private fun Playback.withProblem(state: SongPlayerUi) = copy(problem = state.connectProblem)

@Composable
private fun PlayerSheets(
    state: SongPlayerUi,
    viewModel: SongPlayerViewModel,
    onInstead: () -> Unit,
) {
    val context = LocalContext.current
    when (val sheet = state.sheet) {
        is PlayerSheet.Connect -> {
            FloveBottomSheet(onDismiss = viewModel::closeSheet, accent = ActivityType.Music.color) {
                ConnectSpotify(
                    connecting = state.connecting,
                    problem = state.connectProblem,
                    onConnect = viewModel::connect,
                    onInstead = onInstead.takeIf { sheet.hasInstead },
                    onOpen =
                        sheet.then.firstOrNull()?.let { song ->
                            {
                                viewModel.closeSheet()
                                SongApps.open(context, song.ref)
                            }
                        },
                )
            }
        }

        is PlayerSheet.Trouble -> {
            FloveBottomSheet(onDismiss = viewModel::closeSheet, accent = ActivityType.Music.color) {
                SpotifyTrouble(sheet.problem, onOpenSpotify = {
                    viewModel.closeSheet()
                    SongApps.launch(context, SongService.Spotify)
                })
            }
        }

        is PlayerSheet.Open -> {
            LaunchedEffect(sheet) {
                viewModel.closeSheet()
                SongApps.open(context, sheet.song)
            }
        }

        null -> {
            Unit
        }
    }
}

/** The first time a button needs Spotify (mockup `connect-ask`). */
@Composable
fun ConnectSpotify(
    connecting: Boolean,
    problem: SpotifyProblem?,
    onConnect: () -> Unit,
    onInstead: (() -> Unit)?,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        SheetTitle(stringResource(R.string.connect_title), stringResource(R.string.connect_text), Modifier.weight(1f))
        Turntable(size = FloveTheme.sizes.sceneCard)
    }
    problem?.let {
        Text(stringResource(it.text()), style = FloveTheme.type.small, color = FloveTheme.colors.error)
    }
    FloveButton(
        stringResource(R.string.connect_button),
        onConnect,
        Modifier.fillMaxWidth(),
        leadingIcon = FloveIcons.Music,
        loading = connecting,
    )
    if (onInstead != null) {
        FloveButton(
            stringResource(R.string.setup_pick_instead),
            onInstead,
            Modifier.fillMaxWidth(),
            variant = FloveButtonVariant.Ghost,
        )
    }
    if (onOpen != null) {
        FloveButton(
            stringResource(R.string.play_in_spotify),
            onOpen,
            Modifier.fillMaxWidth(),
            variant = FloveButtonVariant.Ghost,
        )
    }
}

@Composable
fun SpotifyTrouble(
    problem: SpotifyProblem,
    onOpenSpotify: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
    SheetTitle(stringResource(R.string.trouble_title), stringResource(problem.text()))
    FloveButton(
        stringResource(R.string.open_spotify),
        onOpenSpotify,
        Modifier.fillMaxWidth(),
        leadingIcon = FloveIcons.ExternalLink,
    )
}

/** One plain sentence for every way it can fail. */
internal fun SpotifyProblem.text(): Int =
    when (this) {
        SpotifyProblem.NotInstalled -> R.string.trouble_not_installed
        SpotifyProblem.SignedOut -> R.string.trouble_signed_out
        SpotifyProblem.Offline -> R.string.trouble_offline
        SpotifyProblem.SaidNo -> R.string.trouble_said_no
        SpotifyProblem.NotAllowed -> R.string.trouble_not_allowed
        SpotifyProblem.Update -> R.string.trouble_update
        SpotifyProblem.Failed -> R.string.trouble_failed
    }
