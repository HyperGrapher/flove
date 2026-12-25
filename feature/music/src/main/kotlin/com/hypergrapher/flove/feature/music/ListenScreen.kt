package com.hypergrapher.flove.feature.music

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.data.PlayResult
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.FlyingHearts
import com.hypergrapher.flove.core.designsystem.FlyingHeartsState
import com.hypergrapher.flove.core.designsystem.HeroPerson
import com.hypergrapher.flove.core.designsystem.ListenLink
import com.hypergrapher.flove.core.designsystem.ListenPair
import com.hypergrapher.flove.core.designsystem.LocalWindowClass
import com.hypergrapher.flove.core.designsystem.PlayingCover
import com.hypergrapher.flove.core.designsystem.Turntable
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.headerGlow
import com.hypergrapher.flove.core.designsystem.rememberSongTone
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.location.Together
import com.hypergrapher.flove.core.model.music.ListenSession
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.playable
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.SongApps
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.titleText
import kotlinx.coroutines.flow.collect
import java.time.Instant

data class ListenActions(
    val onClose: () -> Unit = {},
    val onJoin: () -> Unit = {},
    /** "Not now", "Take it back" and "Leave". */
    val onLeave: () -> Unit = {},
    val onStart: () -> Unit = {},
    val onInviteAgain: () -> Unit = {},
    val onToggle: () -> Unit = {},
    val onSeek: (Long) -> Unit = {},
    val onNext: () -> Unit = {},
    val onQueue: () -> Unit = {},
    val onHeart: () -> Unit = {},
    val onLastHeart: () -> Unit = {},
    val onKeep: () -> Unit = {},
    val onAgain: () -> Unit = {},
    val onConnect: () -> Unit = {},
    val onOpenSpotify: () -> Unit = {},
)

/** Both of us at the same song (docs/design/14-music.md 8). Closing the page doesn't stop it. */
@Composable
fun ListenRoute(
    onBack: () -> Unit,
    onQueue: () -> Unit,
    viewModel: ListenViewModel = hiltViewModel(),
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val ask = LocalListen.current
    val player = LocalSongPlayer.current
    val context = LocalContext.current
    val flying = remember { FlyingHeartsState() }
    LaunchedEffect(viewModel) { viewModel.stay() }
    LaunchedEffect(viewModel) { viewModel.hearts.collect { flying.send(mine = false) } }
    // Spotify was connected from here: it can start now
    val way = player.playback.way
    var before by remember { mutableStateOf(way) }
    LaunchedEffect(way) {
        if (before == PlayWay.Connect && way == PlayWay.Here) viewModel.again()
        before = way
    }
    KeepScreenOn(ui.phase == ListenPhase.On || ui.phase == ListenPhase.Waiting)
    val song = ui.session?.song?.playable
    ListenContent(
        ui,
        way,
        ListenActions(
            onClose = onBack,
            onJoin = ask.onJoin,
            onLeave = {
                // an invitation is simply gone; after listening the page says how long it was
                val began = ui.session?.beganAt != null
                viewModel.leave { if (!began) onBack() }
            },
            onStart = viewModel::startAnyway,
            onInviteAgain = { song?.let { ask.onInvite(it, 0, false) } },
            onToggle = viewModel::toggle,
            onSeek = viewModel::seekTo,
            onNext = viewModel::next,
            onQueue = onQueue,
            onHeart = {
                flying.send(mine = true)
                viewModel.sendHeart()
            },
            onLastHeart = {
                flying.send(mine = true)
                viewModel.sendLastHeart()
            },
            onKeep = viewModel::keepSongs,
            onAgain = viewModel::again,
            onConnect = { player.actions.onOfferConnect(null) },
            onOpenSpotify = { song?.spotifyRef?.let { SongApps.open(context, it) } },
        ),
        flying = flying,
        now = viewModel::serverNow,
    )
}

/** The phones lie on a table while we listen. */
@Composable
private fun KeepScreenOn(on: Boolean) {
    if (!on) return
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
fun ListenContent(
    ui: ListenUi,
    way: PlayWay,
    actions: ListenActions,
    modifier: Modifier = Modifier,
    flying: FlyingHeartsState = remember { FlyingHeartsState() },
    now: () -> Instant = { ui.now },
    animate: Boolean = true,
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    val scroll = rememberScrollState()
    val song = ui.session?.song?.playable
    val glow = if (song == null) c.violet else rememberSongTone(song.art)
    val phase = ui.phase
    Box(modifier.fillMaxSize().background(c.bg).headerGlow(glow, glow) { scroll.value }) {
        Column(Modifier.fillMaxSize()) {
            ListenTopBar(phase, scroll.value > 0, actions)
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(horizontal = spacing.screen)
                    .navigationBarsPadding()
                    .padding(bottom = spacing.s6),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (ui.session != null) ListenCover(ui.session, phase, animate)
                AnimatedContent(
                    phase,
                    transitionSpec = {
                        (fadeIn(tween(FloveMotion.MEDIUM)) + slideInVertically { it / RISE_PART }) togetherWith
                            fadeOut(tween(FloveMotion.FAST)) using SizeTransform(clip = false)
                    },
                    label = "phase",
                ) { shown ->
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        when (shown) {
                            ListenPhase.Nobody -> Nobody(ui)
                            ListenPhase.Invited -> Invited(ui, way, actions)
                            ListenPhase.Asked -> Asked(ui, way, actions, animate)
                            ListenPhase.NoAnswer -> NoAnswer(ui, actions)
                            ListenPhase.Waiting -> AlmostThere(ui, actions, animate)
                            ListenPhase.On -> Together(ui, way, actions, now, animate)
                            ListenPhase.Over -> WeListened(ui, actions, animate)
                        }
                    }
                }
                ui.trouble?.let {
                    Text(
                        stringResource(it.text()),
                        Modifier.padding(top = spacing.s3),
                        style = FloveTheme.type.small,
                        color = c.error,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        FlyingHearts(flying, Modifier.matchParentSize())
    }
}

private const val RISE_PART = 12

@Composable
private fun ListenTopBar(
    phase: ListenPhase,
    scrolled: Boolean,
    actions: ListenActions,
) = FloveTopBar(
    title = stringResource(R.string.listen_title),
    scrolled = scrolled,
    onClose = actions.onClose,
    actions = {
        if (phase == ListenPhase.On || phase == ListenPhase.Waiting) {
            FloveButton(
                stringResource(R.string.listen_leave),
                actions.onLeave,
                variant = FloveButtonVariant.Ghost,
                size = FloveButtonSize.Small,
            )
        }
    },
)

/** The cover grows when the song starts, its record comes out, and the next song slides in from the right. */
@Composable
private fun ListenCover(
    session: ListenSession,
    phase: ListenPhase,
    animate: Boolean,
) {
    val compact = LocalWindowClass.current.compact
    val sizes = FloveTheme.sizes
    val on = phase == ListenPhase.On
    val target =
        when {
            on && !compact -> sizes.songCoverShared
            on || !compact -> sizes.songCoverWaiting
            else -> sizes.songCoverWaitingSmall
        }
    val size by animateDpAsState(
        target,
        tween(if (animate) FloveMotion.SLOW else 0, easing = FloveMotion.standard),
        label = "cover",
    )
    AnimatedContent(
        session.song,
        contentKey = { it.id },
        transitionSpec = {
            (slideInHorizontally(tween(FloveMotion.SLOW)) { it } + fadeIn(tween(FloveMotion.SLOW))) togetherWith
                (slideOutHorizontally(tween(FloveMotion.SLOW)) { -it } + fadeOut(tween(FloveMotion.MEDIUM))) using
                SizeTransform(clip = false)
        },
        label = "song",
    ) { song ->
        val art = song.playable.art
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            PlayingCover(art, on && session.playing, rememberSongTone(art), size = size, animate = animate)
        }
    }
}

@Composable
internal fun Headline(
    title: String,
    text: String?,
) {
    val c = FloveTheme.colors
    Text(
        title,
        Modifier.padding(top = FloveTheme.spacing.s5),
        style = FloveTheme.type.title,
        color = c.text,
        textAlign = TextAlign.Center,
    )
    if (text != null) {
        Text(
            text,
            Modifier.padding(top = FloveTheme.spacing.s1),
            style = FloveTheme.type.body,
            color = c.text2,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun songLine(song: PlayableSong): String = listOfNotNull(song.titleText(), song.artist).joinToString(", ")

@Composable
internal fun BothOfUs(
    ui: ListenUi,
    link: ListenLink,
    animate: Boolean,
) {
    val people = ui.people
    ListenPair(
        my =
            HeroPerson(
                people.myName.take(1),
                people.myAvatar.toAvatarImage(),
                caption = stringResource(R.string.songs_you),
            ),
        partner =
            HeroPerson(
                people.partnerName.take(1),
                people.partnerAvatar.toAvatarImage(),
                caption = people.partnerName,
            ),
        link = link,
        modifier = Modifier.padding(top = FloveTheme.spacing.s5),
        animate = animate,
    )
}

@Composable
internal fun WideButton(
    text: Int,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    variant: FloveButtonVariant = FloveButtonVariant.Primary,
    loading: Boolean = false,
    top: Dp = FloveTheme.spacing.s3,
) = FloveButton(
    stringResource(text),
    onClick,
    Modifier.fillMaxWidth().padding(top = top),
    variant = variant,
    size = if (variant == FloveButtonVariant.Primary) FloveButtonSize.Large else FloveButtonSize.Medium,
    leadingIcon = icon,
    loading = loading,
)

@Composable
private fun Nobody(ui: ListenUi) =
    EmptyState(
        stringResource(R.string.listen_nobody),
        stringResource(R.string.listen_nobody_text, ui.people.partnerName),
        image = { Turntable(animate = false) },
    )

@Composable
private fun Invited(
    ui: ListenUi,
    way: PlayWay,
    actions: ListenActions,
) {
    val song = ui.session?.song?.playable ?: return
    Headline(stringResource(R.string.listen_invited, ui.people.partnerName), songLine(song))
    WideButton(
        R.string.listen_join,
        actions.onJoin,
        FloveIcons.Headphones,
        loading = ui.busy,
        top = FloveTheme.spacing.s5,
    )
    WideButton(R.string.listen_not_now, actions.onLeave, variant = FloveButtonVariant.Ghost)
    OwnSpotify(ui, way)
}

/** "Each of you hears it from your own Spotify", or what is different without Premium. */
@Composable
private fun OwnSpotify(
    ui: ListenUi,
    way: PlayWay,
) {
    val byHand = way == PlayWay.InSpotify || way == PlayWay.InBrowser
    Note(
        if (byHand) {
            stringResource(R.string.listen_by_hand, ui.people.partnerName)
        } else {
            stringResource(R.string.listen_own_spotify)
        },
        FloveIcons.Music,
    )
}

@Composable
private fun Note(
    text: String,
    icon: ImageVector,
) = FloveCard(Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s4)) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        Icon(icon, null, Modifier.size(FloveTheme.spacing.s4), tint = ActivityType.Music.color)
        Text(text, style = FloveTheme.type.small, color = FloveTheme.colors.text2)
    }
}

@Composable
private fun Asked(
    ui: ListenUi,
    way: PlayWay,
    actions: ListenActions,
    animate: Boolean,
) {
    BothOfUs(ui, ListenLink.Coming, animate)
    val partner = ui.people.partnerName
    Headline(stringResource(R.string.listen_asked, partner), stringResource(R.string.listen_asked_text, partner))
    WideButton(
        R.string.listen_take_back,
        actions.onLeave,
        variant = FloveButtonVariant.Tonal,
        loading = ui.busy,
        top = FloveTheme.spacing.s5,
    )
    OwnSpotify(ui, way)
}

@Composable
private fun NoAnswer(
    ui: ListenUi,
    actions: ListenActions,
) {
    val partner = ui.people.partnerName
    val saidNo =
        ui.session?.endedBy.let { it != null && it != ui.people.myId } && ui.session?.startedBy == ui.people.myId
    Headline(
        if (saidNo) stringResource(R.string.listen_said_no, partner) else stringResource(R.string.listen_ran_out),
        stringResource(if (saidNo) R.string.listen_said_no_text else R.string.listen_ran_out_text),
    )
    FloveButton(
        stringResource(R.string.listen_invite, partner),
        actions.onInviteAgain,
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s5),
        variant = FloveButtonVariant.Tonal,
        leadingIcon = FloveIcons.Headphones,
        loading = ui.busy,
    )
}

@Composable
private fun AlmostThere(
    ui: ListenUi,
    actions: ListenActions,
    animate: Boolean,
) {
    BothOfUs(ui, ListenLink.Coming, animate)
    Headline(
        if (ui.step.loading) {
            stringResource(R.string.listen_loading)
        } else {
            stringResource(R.string.listen_almost, ui.people.partnerName)
        },
        stringResource(R.string.listen_almost_text),
    )
    MyTrouble(ui, actions)
    WideButton(
        R.string.listen_start,
        actions.onStart,
        variant = FloveButtonVariant.Tonal,
        loading = ui.busy,
        top = FloveTheme.spacing.s5,
    )
}

/** What keeps my own phone from playing along, and the one button that helps. */
@Composable
internal fun MyTrouble(
    ui: ListenUi,
    actions: ListenActions,
) {
    val step = ui.step
    val problem = step.problem
    when {
        step.held -> {
            Hint(
                stringResource(R.string.listen_held, ui.people.partnerName),
                stringResource(R.string.listen_back_in),
                actions.onAgain,
            )
        }

        problem == PlayResult.ConnectFirst -> {
            Hint(stringResource(R.string.listen_connect), stringResource(R.string.connect_button), actions.onConnect)
        }

        problem is PlayResult.Failed -> {
            Hint(stringResource(problem.problem.text()), stringResource(R.string.listen_retry), actions.onAgain)
        }

        ui.offline -> {
            Hint(stringResource(R.string.listen_offline), null) {}
        }
    }
}

@Composable
private fun Hint(
    text: String,
    button: String?,
    onClick: () -> Unit,
) {
    val c = FloveTheme.colors
    FloveCard(Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s4), accent = c.amber, edge = true) {
        Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
            Text(text, style = FloveTheme.type.small, color = c.text)
            if (button != null) {
                FloveButton(button, onClick, variant = FloveButtonVariant.Tonal, size = FloveButtonSize.Small)
            }
        }
    }
}
