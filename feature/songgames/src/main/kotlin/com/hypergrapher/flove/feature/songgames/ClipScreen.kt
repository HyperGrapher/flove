package com.hypergrapher.flove.feature.songgames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.data.PlayResult
import com.hypergrapher.flove.core.designsystem.ClipBar
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SegmentedControl
import com.hypergrapher.flove.core.designsystem.SongRow
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.ClipRules
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.PickSong
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.label
import com.hypergrapher.flove.core.ui.songs.rememberHeard
import com.hypergrapher.flove.core.ui.songs.timeText
import com.hypergrapher.flove.core.ui.songs.titleText

data class ClipActions(
    val onBack: () -> Unit = {},
    val onChange: () -> Unit = {},
    val onMove: (Long) -> Unit = {},
    val onLength: (Long) -> Unit = {},
    val onListen: () -> Unit = {},
    val onHint: (String) -> Unit = {},
    val onSend: () -> Unit = {},
    val onConnect: () -> Unit = {},
    val onHum: () -> Unit = {},
    val onWho: () -> Unit = {},
)

/** Pick a song and its seconds, or hum it when one of us can't start songs (mockups `guess-clip`, `guess-free`). */
@Composable
internal fun ClipRoute(
    routes: SongGameRoutes,
    viewModel: ClipViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(true) }
    val player = LocalSongPlayer.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onStop() }
    LaunchedEffect(state.playback.problem) {
        if (state.playback.problem == PlayResult.ConnectFirst) player.actions.onOfferConnect(null)
    }
    ClipContent(
        state,
        ClipActions(
            onBack = routes.onBack,
            onChange = {
                viewModel.onStop()
                picking = true
            },
            onMove = viewModel::moveTo,
            onLength = viewModel::setLength,
            onListen = viewModel::listen,
            onHint = viewModel::hint,
            onSend = { viewModel.send(routes.onClipSent) },
            onConnect = { player.actions.onOfferConnect(null) },
            onHum = { routes.onRecord(state.song?.title, state.song?.artist) },
            onWho = routes.onWho,
        ),
    )
    PickSong(
        picking,
        onPick = viewModel::choose,
        // without a song there is nothing to do on this page
        onClose = {
            picking = false
            if (!viewModel.hasSong) routes.onBack()
        },
    )
}

@Composable
fun ClipContent(
    state: ClipUi,
    actions: ClipActions,
) {
    if (state.block == null) ClipPage(state, actions) else BlockedPage(state, actions)
}

@Composable
private fun ClipPage(
    state: ClipUi,
    actions: ClipActions,
) = SongGamePage(
    stringResource(R.string.clip_title),
    actions.onBack,
    subtitle = stringResource(R.string.clip_step1),
    footer = {
        state.notice?.let { ProblemText(it.text()) }
        FloveButton(
            stringResource(R.string.record_send, state.people.partner),
            actions.onSend,
            Modifier.fillMaxWidth(),
            size = FloveButtonSize.Large,
            leadingIcon = FloveIcons.Send,
            enabled = state.canSend,
            loading = state.sending,
        )
    },
) {
    val song = state.song ?: return@SongGamePage
    SongRow(
        song.art,
        song.titleText(),
        artist = song.artist,
        source = song.ref.service.label(),
        end = {
            FloveButton(
                stringResource(R.string.clip_change),
                actions.onChange,
                variant = FloveButtonVariant.Tonal,
                size = FloveButtonSize.Small,
            )
        },
    )
    Column(
        Modifier.padding(top = FloveTheme.spacing.s2),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        Label(R.string.clip_where)
        val songMs = state.songMs
        if (songMs != null) StartBar(state, songMs, actions.onMove) else StartSteps(state, actions.onMove)
        Label(R.string.clip_how_long)
        SegmentedControl(
            ClipRules.LENGTHS.map { stringResource(R.string.clip_seconds, (it / SECOND_MS).toInt()) },
            ClipRules.LENGTHS.indexOf(state.lengthMs),
            { actions.onLength(ClipRules.LENGTHS[it]) },
            Modifier.fillMaxWidth(),
        )
        ListenFirst(state, actions.onListen)
        FloveTextField(
            state.hint,
            actions.onHint,
            stringResource(R.string.record_hint, state.people.partner),
            Modifier.fillMaxWidth(),
            keyboardOptions =
                KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        )
    }
}

private const val SECOND_MS = 1000L

@Composable
private fun Label(text: Int) =
    Text(
        stringResource(text),
        Modifier.semantics { heading() },
        style = FloveTheme.type.small,
        color = FloveTheme.colors.text2,
    )

/** The whole song with the window over it, and one second back or on for the exact place. */
@Composable
private fun StartBar(
    state: ClipUi,
    songMs: Long,
    onMove: (Long) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
    val c = FloveTheme.colors
    val from = stringResource(R.string.clip_from, timeText(state.startMs))
    val sounding = state.playback.asHum().of(ClipViewModel.DRAFT)
    val heard = rememberHeard(sounding)
    ClipBar(
        start = state.startMs / songMs.toFloat(),
        window = (state.lengthMs / songMs.toFloat()).coerceAtMost(1f),
        onMove = { onMove((it * songMs).toLong()) },
        label = stringResource(R.string.clip_where),
        spoken = from,
        heard = { if (sounding.on && !sounding.loading) heard() else 0f },
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(timeText(0), style = FloveTheme.type.small, color = c.text3)
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            StepButton(FloveIcons.Minus, R.string.clip_earlier) { onMove(state.startMs - ClipRules.STEP_MS) }
            Text(
                from,
                style = FloveTheme.type.small.copy(fontWeight = FontWeight.Bold),
                color = ActivityType.Music.color,
            )
            StepButton(FloveIcons.Plus, R.string.clip_later) { onMove(state.startMs + ClipRules.STEP_MS) }
        }
        Text(timeText(songMs), style = FloveTheme.type.small, color = c.text3)
    }
}

@Composable
private fun StepButton(
    icon: ImageVector,
    label: Int,
    onClick: () -> Unit,
) = FloveIconButton(icon, stringResource(label), onClick)

/** Nobody knows yet how long the song is: minutes and seconds, until Spotify has played it once. */
@Composable
private fun StartSteps(
    state: ClipUi,
    onMove: (Long) -> Unit,
) = FloveCard(Modifier.fillMaxWidth(), padding = FloveTheme.spacing.s3) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            StepButton(FloveIcons.ChevronsLeft, R.string.clip_earlier_ten) { onMove(state.startMs - ClipRules.JUMP_MS) }
            StepButton(FloveIcons.Minus, R.string.clip_earlier) { onMove(state.startMs - ClipRules.STEP_MS) }
            Text(
                timeText(state.startMs),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = FloveTheme.type.title,
                color = ActivityType.Music.color,
            )
            StepButton(FloveIcons.Plus, R.string.clip_later) { onMove(state.startMs + ClipRules.STEP_MS) }
            StepButton(FloveIcons.ChevronsRight, R.string.clip_later_ten) { onMove(state.startMs + ClipRules.JUMP_MS) }
        }
        Text(
            stringResource(R.string.clip_listen_once),
            style = FloveTheme.type.caption,
            color = FloveTheme.colors.text3,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ListenFirst(
    state: ClipUi,
    onListen: () -> Unit,
) {
    val on = state.playback.isOn(ClipViewModel.DRAFT)
    val playing = on && !state.playback.loading
    FloveButton(
        stringResource(if (playing) R.string.clip_listen_stop else R.string.clip_listen_first),
        onListen,
        Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Tonal,
        leadingIcon = if (playing) FloveIcons.Pause else FloveIcons.Play,
        enabled = !state.looking,
        loading = state.looking || (on && state.playback.loading),
    )
    if (state.playback.problem is PlayResult.Failed) ProblemText(stringResource(R.string.guess_listen_failed))
}

@Composable
private fun ClipNotice.text(): String =
    stringResource(
        when (this) {
            ClipNotice.Offline -> R.string.guess_offline
            ClipNotice.Failed -> R.string.guess_failed
            ClipNotice.Limit -> R.string.clip_limit
        },
    )

/** One of us can't start songs from here, or Spotify doesn't have this one: nobody gets stuck. */
@Composable
private fun BlockedPage(
    state: ClipUi,
    actions: ClipActions,
) {
    val connect = state.block == ClipBlock.Connect
    SongGamePage(
        stringResource(R.string.clip_title),
        actions.onBack,
        glow = if (connect) ActivityType.Music.color else FloveTheme.colors.rose,
    ) { Blocked(state, connect, actions) }
}

@Composable
private fun Blocked(
    state: ClipUi,
    connect: Boolean,
    actions: ClipActions,
) {
    val song = state.song ?: return
    SceneArt(
        if (connect) Scene.Record else Scene.Hum,
        Modifier.padding(top = FloveTheme.spacing.s3),
        size = FloveTheme.sizes.sceneEmpty,
    )
    Text(
        stringResource(if (connect) R.string.clip_connect_title else R.string.clip_hum_instead),
        Modifier.semantics { heading() },
        style = FloveTheme.type.title,
        color = FloveTheme.colors.text,
        textAlign = TextAlign.Center,
    )
    Text(
        when (state.block) {
            ClipBlock.NoSong -> stringResource(R.string.clip_not_there)
            ClipBlock.Me -> stringResource(R.string.clip_cant_me)
            ClipBlock.Partner -> stringResource(R.string.clip_cant_partner, state.people.partner)
            else -> stringResource(R.string.clip_connect_body)
        },
        style = FloveTheme.type.body,
        color = FloveTheme.colors.text2,
        textAlign = TextAlign.Center,
    )
    SongRow(song.art, song.titleText(), artist = song.artist, source = song.ref.service.label())
    if (connect) {
        FloveButton(
            stringResource(R.string.clip_connect),
            actions.onConnect,
            Modifier.fillMaxWidth(),
            size = FloveButtonSize.Large,
            leadingIcon = FloveIcons.Headphones,
        )
    }
    FloveButton(
        stringResource(R.string.clip_hum),
        actions.onHum,
        Modifier.fillMaxWidth(),
        size = if (connect) FloveButtonSize.Medium else FloveButtonSize.Large,
        variant = if (connect) FloveButtonVariant.Tonal else FloveButtonVariant.Primary,
        leadingIcon = FloveIcons.Mic,
    )
    if (state.block == ClipBlock.NoSong) {
        FloveButton(
            stringResource(R.string.clip_other_song),
            actions.onChange,
            Modifier.fillMaxWidth(),
            variant = FloveButtonVariant.Tonal,
        )
    } else if (!connect) {
        FloveButton(
            stringResource(R.string.who_title),
            actions.onWho,
            Modifier.fillMaxWidth(),
            variant = FloveButtonVariant.Tonal,
        )
    }
}
