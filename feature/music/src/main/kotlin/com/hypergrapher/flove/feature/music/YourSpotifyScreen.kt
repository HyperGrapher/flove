package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.data.AccountWork
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveSwitch
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.SongArt
import com.hypergrapher.flove.core.designsystem.SongCover
import com.hypergrapher.flove.core.designsystem.SongCoverBox
import com.hypergrapher.flove.core.designsystem.Turntable
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.headerGlow
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.AccountProblem
import com.hypergrapher.flove.core.model.music.OurPlaylist
import com.hypergrapher.flove.core.model.music.SpotifyPart
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.songs.SongApps
import kotlinx.coroutines.flow.onStart

private const val OFF_ALPHA = 0.5f
private const val COVERS_PER_LINE = 2

data class YourSpotifyActions(
    val onBack: () -> Unit = {},
    val onTurn: (SpotifyPart, Boolean) -> Unit = { _, _ -> },
    val onAgain: () -> Unit = {},
    val onOpenPlaylist: (OurPlaylist) -> Unit = {},
    val onDisconnect: () -> Unit = {},
)

/** Settings, Music, "Your Spotify" (mockups `account…`). */
@Composable
fun YourSpotifyRoute(
    onBack: () -> Unit,
    viewModel: YourSpotifyViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val page by viewModel.page.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    LaunchedEffect(page) {
        page?.let {
            viewModel.pageOpened()
            SongApps.signIn(context, it)
        }
    }
    YourSpotifyContent(
        state,
        YourSpotifyActions(
            onBack = onBack,
            onTurn = viewModel::turn,
            onAgain = viewModel::again,
            onOpenPlaylist = { SongApps.openPlaylist(context, it.url) },
            onDisconnect = viewModel::disconnect,
        ),
    )
}

@Composable
fun YourSpotifyContent(
    state: YourSpotifyUi,
    actions: YourSpotifyActions,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    val scroll = rememberScrollState()
    val green = ActivityType.Music.color
    Column(modifier.fillMaxSize().background(c.bg).headerGlow(green, c.violet) { scroll.value }) {
        FloveTopBar(
            stringResource(R.string.account_title),
            scrolled = scroll.value > 0,
            onBack = actions.onBack,
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = spacing.screen)
                .navigationBarsPadding()
                .padding(bottom = spacing.s6),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            val account = state.account
            if (account == null) {
                if (state.offline) {
                    Text(stringResource(R.string.songs_error_offline), style = FloveTheme.type.body, color = c.text2)
                }
                return@Column
            }
            if (account.again) ConnectAgain(state.work, actions.onAgain)
            state.work.problem?.let {
                Text(
                    stringResource(it.text()),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = FloveTheme.type.small,
                    color = c.error,
                )
            }
            Switches(state, actions.onTurn)
            if (!state.broken) {
                SectionHeader(stringResource(R.string.account_playlist_heading), Modifier.padding(top = spacing.s3))
                val playlist = account.playlist
                if (playlist == null) {
                    CreatePlaylist(state.work, animate) { actions.onTurn(SpotifyPart.Playlist, true) }
                } else {
                    PlaylistCard(playlist, state.covers) { actions.onOpenPlaylist(playlist) }
                }
            }
            if (account.connected) {
                FloveButton(
                    stringResource(R.string.account_disconnect),
                    actions.onDisconnect,
                    Modifier.fillMaxWidth().padding(top = spacing.s3),
                    variant = FloveButtonVariant.Ghost,
                    enabled = !state.work.busy,
                )
            }
        }
    }
}

@Composable
private fun Switches(
    state: YourSpotifyUi,
    onTurn: (SpotifyPart, Boolean) -> Unit,
) {
    val c = FloveTheme.colors
    ListGroup(Modifier.alpha(if (state.broken) OFF_ALPHA else 1f)) {
        listOf(
            PartLook(
                SpotifyPart.Now,
                stringResource(R.string.account_now, state.partner),
                stringResource(R.string.account_now_text),
                FloveIcons.Radio,
                ActivityType.Music.color,
            ),
            PartLook(
                SpotifyPart.Recent,
                stringResource(R.string.account_recent),
                stringResource(R.string.account_recent_text),
                FloveIcons.History,
                c.violet2,
            ),
            PartLook(
                SpotifyPart.Taste,
                stringResource(R.string.account_taste),
                stringResource(R.string.account_taste_text, state.partner),
                FloveIcons.Users,
                c.rose,
            ),
        ).forEach { look ->
            ListRow(
                look.title,
                icon = look.icon,
                tint = look.tint,
                subtitle = look.text,
                divider = look.part != SpotifyPart.Taste,
                trailing = {
                    FloveSwitch(
                        state.isOn(look.part),
                        { onTurn(look.part, it) },
                        enabled = !state.broken && !state.work.busy,
                    )
                },
            )
        }
    }
}

private class PartLook(
    val part: SpotifyPart,
    val title: String,
    val text: String,
    val icon: ImageVector,
    val tint: Color,
)

/** Spotify's yes lasts half a year (mockup `account-again`). */
@Composable
private fun ConnectAgain(
    work: AccountWork,
    onAgain: () -> Unit,
) {
    val c = FloveTheme.colors
    FloveCard(Modifier.fillMaxWidth(), accent = c.amber) {
        Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
            ) {
                Icon(FloveIcons.RefreshCw, null, Modifier.size(FloveTheme.spacing.s6), tint = c.amber)
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.account_again),
                        style = FloveTheme.type.cardTitle,
                        color = c.text,
                    )
                    Text(
                        stringResource(R.string.account_again_text),
                        style = FloveTheme.type.small,
                        color = c.text2,
                    )
                }
            }
            FloveButton(
                stringResource(R.string.account_connect),
                onAgain,
                Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Light,
                loading = work.busy && work.part == null,
            )
        }
    }
}

@Composable
private fun CreatePlaylist(
    work: AccountWork,
    animate: Boolean,
    onCreate: () -> Unit,
) {
    val c = FloveTheme.colors
    FloveCard(Modifier.fillMaxWidth(), accent = ActivityType.Music.color) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
                Text(
                    stringResource(R.string.account_playlist_title),
                    style = FloveTheme.type.cardTitle,
                    color = c.text,
                )
                Text(stringResource(R.string.account_playlist_text), style = FloveTheme.type.small, color = c.text2)
                FloveButton(
                    stringResource(R.string.account_playlist_create),
                    onCreate,
                    size = FloveButtonSize.Small,
                    loading = work.busy && work.part == SpotifyPart.Playlist,
                    enabled = !work.busy,
                )
            }
            Turntable(size = FloveTheme.sizes.sceneCard, animate = animate)
        }
    }
}

@Composable
private fun PlaylistCard(
    playlist: OurPlaylist,
    covers: List<SongArt>,
    onOpen: () -> Unit,
) {
    val c = FloveTheme.colors
    val all = playlist.songs + playlist.leftOut
    val count = pluralStringResource(R.plurals.account_playlist_count, all, playlist.songs, all)
    val state = stringResource(if (playlist.waits) R.string.account_playlist_waits else R.string.account_playlist_done)
    Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        FloveCard(Modifier.fillMaxWidth(), accent = ActivityType.Music.color, onClick = onOpen) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4),
            ) {
                if (covers.size == COVERS_PER_LINE * COVERS_PER_LINE) {
                    CoverSquare(covers)
                } else {
                    covers.firstOrNull()?.let { SongCover(it, size = FloveTheme.sizes.sceneSmall) }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.songs_title),
                        style = FloveTheme.type.cardTitle,
                        color = c.text,
                    )
                    Text(
                        stringResource(R.string.songs_by, count, state),
                        style = FloveTheme.type.small,
                        color = c.text2,
                    )
                }
                Icon(
                    FloveIcons.ExternalLink,
                    stringResource(R.string.open_spotify),
                    Modifier.size(FloveTheme.spacing.s5),
                    tint = c.text,
                )
            }
        }
        Text(
            listOfNotNull(
                stringResource(R.string.account_playlist_follows),
                playlist.leftOut.takeIf { it > 0 }?.let {
                    pluralStringResource(R.plurals.account_playlist_left_out, it, it)
                },
            ).joinToString(" "),
            style = FloveTheme.type.small,
            color = c.text2,
        )
    }
}

/** Four covers as one picture, the way Spotify shows a playlist. */
@Composable
private fun CoverSquare(covers: List<SongArt>) =
    Column(Modifier.size(FloveTheme.sizes.sceneSmall).clip(RoundedCornerShape(FloveTheme.radii.md))) {
        covers.chunked(COVERS_PER_LINE).forEach { line ->
            Row(Modifier.weight(1f)) {
                line.forEach { SongCoverBox(it, Modifier.weight(1f).fillMaxHeight(), 0.dp) }
            }
        }
    }

internal fun AccountProblem.text(): Int =
    when (this) {
        AccountProblem.SaidNo -> R.string.account_problem_said_no
        AccountProblem.NotListed -> R.string.trouble_not_allowed
        AccountProblem.Again -> R.string.account_problem_again
        AccountProblem.Offline -> R.string.songs_error_offline
        AccountProblem.Failed -> R.string.account_problem_failed
    }
