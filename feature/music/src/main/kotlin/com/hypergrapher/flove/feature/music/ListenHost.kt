package com.hypergrapher.flove.feature.music

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.GlassSurface
import com.hypergrapher.flove.core.designsystem.MiniPlayer
import com.hypergrapher.flove.core.designsystem.MiniPlayerLabels
import com.hypergrapher.flove.core.designsystem.SongCover
import com.hypergrapher.flove.core.designsystem.SoundBars
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.floveGlow
import com.hypergrapher.flove.core.designsystem.rememberSongTone
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.ListenSession
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.playable
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.titleText
import kotlinx.coroutines.delay
import java.time.Instant
import com.hypergrapher.flove.core.ui.R as UiR

/** What a screen can ask of "Listen together". */
@Immutable
data class ListenAsk(
    val ui: ListenUi = ListenUi(),
    /** Asks my partner; while we listen, the song plays for both. */
    val onInvite: (PlayableSong, positionMs: Long, fill: Boolean) -> Unit = { _, _, _ -> },
    val onJoin: () -> Unit = {},
    val onToggle: () -> Unit = {},
    /** Not wanted right now: the banner goes, the invitation stays. */
    val onHideBanner: () -> Unit = {},
    val bannerHidden: String? = null,
    val serverNow: () -> Instant = Instant::now,
) {
    /** The invitation the banner is about. */
    val invitation: ListenSession?
        get() = ui.session?.takeIf { ui.phase == ListenPhase.Invited && it.id != bannerHidden }

    /** Both of us are on the way or listening, or I wait for a yes. */
    val running: Boolean get() = ui.phase in listOf(ListenPhase.Asked, ListenPhase.Waiting, ListenPhase.On)
}

val LocalListen = compositionLocalOf { ListenAsk() }

private const val WAIT_FOR_SPOTIFY_MS = 180_000L

/**
 * Lets every screen inside [content] start a session or join one, and connects Spotify first where that is missing.
 * [onOpen] opens the page.
 */
@Composable
fun ListenHost(
    onOpen: () -> Unit,
    viewModel: ListenViewModel = hiltViewModel(),
    content: @Composable () -> Unit,
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val player by rememberUpdatedState(LocalSongPlayer.current)
    val open by rememberUpdatedState(onOpen)
    var hidden by rememberSaveable { mutableStateOf<String?>(null) }
    // what goes on as soon as Spotify is connected
    var then by remember { mutableStateOf<(() -> Unit)?>(null) }
    val way = player.playback.way
    LaunchedEffect(way, then) {
        val next = then ?: return@LaunchedEffect
        if (way == PlayWay.Connect) delay(WAIT_FOR_SPOTIFY_MS) else next()
        then = null
    }
    val connected =
        remember(viewModel) {
            { go: () -> Unit ->
                if (player.playback.way == PlayWay.Connect) {
                    then = go
                    player.actions.onOfferConnect(null)
                } else {
                    go()
                }
            }
        }
    val ask =
        remember(ui, hidden) {
            ListenAsk(
                ui = ui,
                onInvite = { song, at, fill -> connected { viewModel.invite(song, at, fill) { open() } } },
                onJoin = { connected { viewModel.join { open() } } },
                onToggle = viewModel::toggle,
                onHideBanner = { hidden = ui.session?.id },
                bannerHidden = hidden,
                serverNow = viewModel::serverNow,
            )
        }
    CompositionLocalProvider(LocalListen provides ask, content = content)
    ui.trouble?.let { trouble ->
        FloveBottomSheet(onDismiss = viewModel::closeTrouble, accent = ActivityType.Music.color) {
            ListenTroubleText(trouble, viewModel::closeTrouble)
        }
    }
}

@Composable
internal fun ListenTroubleText(
    trouble: ListenTrouble,
    onClose: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
    SheetTitle(stringResource(R.string.listen_trouble), stringResource(trouble.text()))
    FloveButton(
        stringResource(R.string.listen_ok),
        onClose,
        Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Tonal,
    )
}

internal fun ListenTrouble.text(): Int =
    when (this) {
        ListenTrouble.Offline -> R.string.listen_trouble_offline
        ListenTrouble.NotInSpotify -> R.string.listen_trouble_no_song
        ListenTrouble.Full -> R.string.listen_trouble_full
        ListenTrouble.Gone -> R.string.listen_trouble_gone
        ListenTrouble.Failed -> R.string.listen_trouble_failed
    }

/** Where the shared song is, with every frame. Read it while drawing. */
@Composable
internal fun rememberListenPosition(
    session: ListenSession,
    now: () -> Instant,
    moving: Boolean = true,
): LongState {
    val position = remember(session) { mutableLongStateOf(session.positionAt(now())) }
    if (session.playing && moving) {
        LaunchedEffect(session) {
            while (true) withInfiniteAnimationFrameMillis { position.longValue = session.positionAt(now()) }
        }
    }
    return position
}

/** "Listening with Deniz" above the tab bar while the page is closed. A tap opens it again. */
@Composable
fun ListenMiniBar(
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val ask = LocalListen.current
    val session = ask.ui.session ?: return
    val on = ask.ui.phase == ListenPhase.On
    val song = session.song.playable
    val position = rememberListenPosition(session, ask.serverNow, moving = animate)
    val length = session.song.durationMs ?: 0
    val playing = on && session.playing
    MiniPlayer(
        art = song.art,
        title = song.titleText(),
        line =
            stringResource(
                if (on) R.string.listen_with else R.string.listen_waiting_for,
                ask.ui.people.partnerName,
            ),
        playing = playing,
        fraction = { if (length > 0) position.longValue / length.toFloat() else 0f },
        labels =
            MiniPlayerLabels(
                open = stringResource(R.string.listen_title),
                toggle = stringResource(if (playing) UiR.string.player_pause else UiR.string.player_play),
                close = "",
            ),
        onOpen = onOpen,
        // before both are there a tap leads to the page, where it says what is missing
        onToggle = if (on) ask.onToggle else onOpen,
        onClose = null,
        modifier = modifier,
        live = true,
        animate = animate,
    )
}

/** My partner asks while Flove is open: a card that slides in from above, over whatever is on. */
@Composable
fun BoxScope.ListenBanner(
    visible: Boolean,
    onOpen: () -> Unit,
) {
    val ask = LocalListen.current
    val invitation = ask.invitation
    var last by remember { mutableStateOf(invitation) }
    if (invitation != null) last = invitation
    AnimatedVisibility(
        visible && invitation != null,
        Modifier.align(Alignment.TopCenter),
        enter =
            slideInVertically(spring(dampingRatio = SPRING, stiffness = Spring.StiffnessMediumLow)) { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
    ) {
        val shown = last ?: return@AnimatedVisibility
        InvitationCard(
            ask.ui.people,
            shown,
            InvitationActions(ask.onJoin, onOpen, ask.onHideBanner),
            busy = ask.ui.busy,
            Modifier.statusBarsPadding().padding(horizontal = FloveTheme.spacing.s3, vertical = FloveTheme.spacing.s2),
        )
    }
}

private const val SPRING = 0.72f

data class InvitationActions(
    val onJoin: () -> Unit = {},
    val onOpen: () -> Unit = {},
    val onHide: () -> Unit = {},
)

@Composable
fun InvitationCard(
    people: SongPeople,
    session: ListenSession,
    actions: InvitationActions,
    busy: Boolean,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    val song = session.song.playable
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    val tone = rememberSongTone(song.art)
    GlassSurface(modifier.fillMaxWidth().floveGlow(tone, shape), shape = shape) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(c.surface)
                .background(Brush.horizontalGradient(listOf(tone.copy(alpha = BANNER_TONE), Color.Transparent)))
                .clickable(role = Role.Button, onClick = actions.onOpen)
                .padding(spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.s3),
            ) {
                SongCover(song.art, size = FloveTheme.sizes.songCoverRow)
                Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text(
                        stringResource(R.string.listen_invited, people.partnerName),
                        style = FloveTheme.type.label.copy(fontWeight = FontWeight.Bold),
                        color = c.text,
                    )
                    Text(
                        listOfNotNull(song.titleText(), song.artist).joinToString(", "),
                        style = FloveTheme.type.small,
                        color = c.text2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SoundBars(animate = animate)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
                FloveButton(
                    stringResource(R.string.listen_join),
                    actions.onJoin,
                    Modifier.weight(1f),
                    size = FloveButtonSize.Small,
                    leadingIcon = FloveIcons.Headphones,
                    loading = busy,
                )
                FloveButton(
                    stringResource(R.string.listen_later),
                    actions.onHide,
                    Modifier.weight(1f),
                    variant = FloveButtonVariant.Tonal,
                    size = FloveButtonSize.Small,
                )
            }
        }
    }
}

private const val BANNER_TONE = 0.22f
