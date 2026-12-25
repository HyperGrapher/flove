package com.hypergrapher.flove.feature.music

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.PlayingCover
import com.hypergrapher.flove.core.designsystem.SongCover
import com.hypergrapher.flove.core.designsystem.Turntable
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.headerGlow
import com.hypergrapher.flove.core.designsystem.rememberSongTone
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongRules
import com.hypergrapher.flove.core.model.music.playable
import com.hypergrapher.flove.core.ui.songs.LocalSongBook
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.SongApps
import com.hypergrapher.flove.core.ui.songs.SongQuote
import com.hypergrapher.flove.core.ui.songs.SongReactions
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.clockText
import com.hypergrapher.flove.core.ui.songs.dayText
import com.hypergrapher.flove.core.ui.songs.icon
import com.hypergrapher.flove.core.ui.songs.label
import com.hypergrapher.flove.core.ui.songs.titleText
import java.time.ZoneId
import com.hypergrapher.flove.core.designsystem.R as DesignR
import com.hypergrapher.flove.core.ui.R as UiR

data class SongActions(
    val onBack: () -> Unit = {},
    val onMenu: () -> Unit = {},
    val onRename: () -> Unit = {},
    val onOpen: () -> Unit = {},
    val onReact: (SongReaction?) -> Unit = {},
    /** Plays the voice of a kept hum. */
    val onListen: () -> Unit = {},
)

private enum class SongSheet { Menu, Rename, Remove }

/** One song: large, in the light of its cover (docs/design/14-music.md 5.3). */
@Composable
fun SongRoute(
    songId: String,
    onBack: () -> Unit,
    viewModel: SongViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var sheet by rememberSaveable { mutableStateOf<SongSheet?>(null) }
    LaunchedEffect(songId) { viewModel.start(songId) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onStop() }
    val installed = state.song?.let { SongApps.installed(context, it.ref.service) } ?: true
    SongContent(
        state,
        installed,
        SongActions(
            onBack = onBack,
            onMenu = { sheet = SongSheet.Menu },
            onRename = { sheet = SongSheet.Rename },
            onOpen = { state.song?.let { SongApps.open(context, it.ref) } },
            onReact = viewModel::react,
            onListen = viewModel::listen,
        ),
    )
    val song = state.song ?: return
    val ours = LocalSongBook.current.ourSongId == song.id
    when (sheet) {
        SongSheet.Menu -> {
            FloveBottomSheet(onDismiss = { sheet = null }) {
                SongMenu(
                    state.mine,
                    // your own voice is no song of the couple
                    ours.takeUnless { state.isHum },
                    onOurs = { viewModel.makeOurs(!ours) { sheet = null } },
                    onRename = { sheet = SongSheet.Rename },
                    onRemove = { sheet = SongSheet.Remove },
                )
                state.error?.let {
                    Text(
                        stringResource(it.text()),
                        Modifier.padding(top = FloveTheme.spacing.s3),
                        style = FloveTheme.type.small,
                        color = FloveTheme.colors.error,
                    )
                }
            }
        }

        SongSheet.Rename -> {
            FloveBottomSheet(onDismiss = { sheet = null }, accent = ActivityType.Music.color) {
                RenameSong(song, state) { title, artist -> viewModel.rename(title, artist) { sheet = null } }
            }
        }

        SongSheet.Remove -> {
            FloveBottomSheet(onDismiss = { if (!state.busy) sheet = null }) {
                RemoveSong(state, onRemove = { viewModel.remove(onBack) }, onKeep = { sheet = null })
            }
        }

        null -> {
            Unit
        }
    }
}

@Composable
fun SongContent(
    state: SongUi,
    installed: Boolean,
    actions: SongActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val scroll = rememberScrollState()
    val song = state.song
    val glow = if (song == null) c.violet else rememberSongTone(song.art)
    Column(modifier.fillMaxSize().background(c.bg).headerGlow(glow, glow) { scroll.value }) {
        FloveTopBar(
            title = "",
            onBack = actions.onBack,
            scrolled = scroll.value > 0,
            actions = {
                // of a hum that my partner kept there is nothing to change
                if (song != null && (state.mine || !state.isHum)) {
                    FloveIconButton(FloveIcons.MoreVertical, stringResource(DesignR.string.cd_more), actions.onMenu)
                }
            },
        )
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
            when {
                song != null -> {
                    OneSong(state, song, installed, actions)
                }

                state.gone -> {
                    EmptyState(
                        stringResource(R.string.song_gone_title),
                        stringResource(R.string.song_gone_body),
                        image = { Turntable(animate = false) },
                    )
                }
            }
        }
    }
}

@Composable
private fun OneSong(
    state: SongUi,
    song: Song,
    installed: Boolean,
    actions: SongActions,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val player = LocalSongPlayer.current
    val sounds = player.playback.isPlaying(song) || state.humming.of(song.id).on
    PlayingCover(song.art, sounds, rememberSongTone(song.art))
    Text(
        song.titleText(),
        Modifier.padding(top = spacing.s5),
        style = FloveTheme.type.title,
        color = c.text,
        textAlign = TextAlign.Center,
    )
    song.artist?.let { Text(it, style = FloveTheme.type.body, color = c.text2, textAlign = TextAlign.Center) }
    AnimatedVisibility(
        LocalSongBook.current.ourSongId == song.id,
        enter = fadeIn() + scaleIn(),
        exit =
            fadeOut() + scaleOut(),
    ) {
        FlovePill(
            stringResource(UiR.string.song_ours),
            Modifier.padding(top = spacing.s2),
            tone = FlovePillTone.Mint,
            icon = FloveIcons.HeartHandshake,
        )
    }
    if (song.title == null && state.mine) {
        FloveButton(
            stringResource(R.string.song_name_it),
            actions.onRename,
            variant = FloveButtonVariant.Ghost,
            size = FloveButtonSize.Small,
        )
    }
    if (state.isHum) {
        HumPlayArea(song, state.humming, actions.onListen)
    } else {
        SongPlayArea(song.playable(), installed, actions.onOpen)
        TogetherButton(song.playable(), Modifier.fillMaxWidth().padding(top = spacing.s3))
    }
    FloveCard(
        Modifier.fillMaxWidth().padding(top = spacing.s4),
        accent = if (state.mine) c.violet2 else c.rose,
        edge = true,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
            FromLine(state, song)
            song.note?.let { SongQuote(it) }
            if (state.mine) {
                state.theirReaction?.let { TheirReaction(state.people.partnerName, it) }
            } else {
                SongReactions(state.myReaction, actions.onReact)
            }
            state.error?.let { Text(stringResource(it.text()), style = FloveTheme.type.small, color = c.error) }
        }
    }
}

/** "Deniz: On fire" under my song. */
@Composable
internal fun TheirReaction(
    partner: String,
    reaction: SongReaction,
) = FlovePill(
    stringResource(R.string.songs_their_reaction, partner, reaction.label()),
    tone = FlovePillTone.Rose,
    icon = reaction.icon,
)

/** Who sent it, and when: on my clock, and on my partner's when it says something else. */
@Composable
private fun FromLine(
    state: SongUi,
    song: Song,
) {
    val c = FloveTheme.colors
    val here = clockText(song.createdAt)
    val there = state.otherZone
    val clocks =
        if (there == null) {
            here
        } else {
            stringResource(R.string.song_two_clocks, here, clockText(song.createdAt, there), state.people.partnerName)
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        SongFace(state.people, state.mine)
        Column(Modifier.weight(1f)) {
            Text(
                if (state.mine) stringResource(R.string.songs_you) else state.people.partnerName,
                style = FloveTheme.type.small.copy(fontWeight = FontWeight.Bold),
                color = c.text,
            )
            Text(
                stringResource(R.string.song_when, dayText(song.createdAt, state.now, ZoneId.systemDefault()), clocks),
                style = FloveTheme.type.caption,
                color = c.text2,
            )
        }
    }
}

@Composable
internal fun SongMenu(
    mine: Boolean,
    /** Null when it can't be our song. */
    ours: Boolean?,
    onOurs: () -> Unit,
    onRename: () -> Unit,
    onRemove: () -> Unit,
) = ListGroup {
    if (ours != null) {
        ListRow(
            stringResource(if (ours) R.string.our_song_not else R.string.our_song_make),
            icon = FloveIcons.HeartHandshake,
            tint = ActivityType.Music.color,
            divider = mine,
            onClick = onOurs,
        )
    }
    if (!mine) return@ListGroup
    ListRow(stringResource(R.string.song_name_it), icon = FloveIcons.Pencil, onClick = onRename)
    ListRow(
        stringResource(R.string.song_remove),
        icon = FloveIcons.Trash2,
        danger = true,
        divider = false,
        onClick = onRemove,
    )
}

@Composable
internal fun RenameSong(
    song: Song,
    state: SongUi,
    onSave: (String, String) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf(song.title.orEmpty()) }
    var artist by rememberSaveable { mutableStateOf(song.artist.orEmpty()) }
    Column(
        Modifier.imePadding().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4),
    ) {
        SheetTitle(stringResource(R.string.song_name_it), null)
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
        state.error?.let {
            Text(stringResource(it.text()), style = FloveTheme.type.small, color = FloveTheme.colors.error)
        }
        FloveButton(
            stringResource(R.string.song_save),
            {
                // what the service already says stays the service's words, so a later look-up can still correct it
                onSave(
                    title.takeIf { it.trim() != song.track?.title }.orEmpty(),
                    artist.takeIf { it.trim() != song.track?.artist }.orEmpty(),
                )
            },
            Modifier.fillMaxWidth(),
            enabled = title.isNotBlank() || song.track != null,
            loading = state.busy,
        )
    }
}

@Composable
internal fun RemoveSong(
    state: SongUi,
    onRemove: () -> Unit,
    onKeep: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
    SheetTitle(
        stringResource(R.string.song_remove_title),
        stringResource(R.string.song_remove_body, state.people.partnerName),
    )
    state.error?.let { Text(stringResource(it.text()), style = FloveTheme.type.small, color = FloveTheme.colors.error) }
    FloveButton(
        stringResource(R.string.song_remove),
        onRemove,
        Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Danger,
        loading = state.busy,
    )
    FloveButton(
        stringResource(DesignR.string.action_cancel),
        onKeep,
        Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Ghost,
    )
}
