package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.data.PlayResult
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.ListenLink
import com.hypergrapher.flove.core.designsystem.PlayButton
import com.hypergrapher.flove.core.designsystem.SeekBar
import com.hypergrapher.flove.core.designsystem.SongCover
import com.hypergrapher.flove.core.designsystem.pressScale
import com.hypergrapher.flove.core.model.location.Together
import com.hypergrapher.flove.core.model.music.ListenSession
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.playable
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.clockText
import com.hypergrapher.flove.core.ui.songs.share
import com.hypergrapher.flove.core.ui.songs.timeText
import com.hypergrapher.flove.core.ui.songs.titleText
import java.time.Instant
import com.hypergrapher.flove.core.ui.R as UiR

/** The song we hear, with both of us, what comes next and the clocks (mockups `together`, `together-free`). */
@Composable
internal fun Together(
    ui: ListenUi,
    way: PlayWay,
    actions: ListenActions,
    now: () -> Instant,
    animate: Boolean,
) {
    val session = ui.session ?: return
    val song = session.song.playable
    val byHand = ui.step.problem == PlayResult.OpenIt || way == PlayWay.InSpotify || way == PlayWay.InBrowser
    Headline(song.titleText(), song.artist)
    BothOfUs(
        ui,
        when {
            byHand || ui.step.held || ui.step.problem != null -> ListenLink.OnlyThem
            session.playing -> ListenLink.Together
            else -> ListenLink.Paused
        },
        animate,
    )
    // above the player, so it is seen without scrolling
    if (!byHand) MyTrouble(ui, actions)
    SharedProgress(session, if (byHand) null else actions.onSeek, now, animate)
    if (byHand) {
        ByHand(ui, actions)
    } else {
        Controls(session, actions, animate)
    }
    NextUp(session, actions)
    Footer(ui)
}

@Composable
private fun SharedProgress(
    session: ListenSession,
    onSeek: ((Long) -> Unit)?,
    now: () -> Instant,
    animate: Boolean,
) {
    val length = session.song.durationMs ?: return
    val c = FloveTheme.colors
    val position = rememberListenPosition(session, now, moving = animate)
    var held by remember { mutableStateOf<Float?>(null) }
    val shown by remember(session) {
        derivedStateOf { timeText(held?.let { (it * length).toLong() } ?: position.longValue) }
    }
    val end = timeText(length)
    Column(Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s3)) {
        SeekBar(
            fraction = { position.longValue / length.toFloat() },
            spoken = stringResource(R.string.player_place, shown, end),
            onSeek = onSeek?.let { seek -> { share -> seek((share * length).toLong()) } },
            onHold = { held = it },
        )
        Row(
            Modifier.fillMaxWidth().padding(top = if (onSeek == null) FloveTheme.spacing.s2 else 0.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(shown, style = FloveTheme.type.caption, color = c.text2)
            Text(end, style = FloveTheme.type.caption, color = c.text2)
        }
    }
}

@Composable
private fun Controls(
    session: ListenSession,
    actions: ListenActions,
    animate: Boolean,
) = Row(
    Modifier.padding(top = FloveTheme.spacing.s2),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s5),
) {
    RoundButton(
        FloveIcons.Heart,
        stringResource(R.string.live_heart),
        actions.onHeart,
        tint = FloveTheme.colors.roseIcon,
    )
    PlayButton(
        playing = session.playing,
        contentDescription = stringResource(if (session.playing) UiR.string.player_pause else UiR.string.player_play),
        onClick = actions.onToggle,
        big = true,
        animate = animate,
    )
    RoundButton(FloveIcons.ListMusic, stringResource(R.string.listen_queue), actions.onQueue)
}

@Composable
private fun RoundButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: Color = FloveTheme.colors.text,
) {
    val c = FloveTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(FloveTheme.sizes.touch)
            .pressScale(interaction)
            .background(c.fillFaint, CircleShape)
            .border(1.dp, c.line2, CircleShape)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(FloveTheme.spacing.s5), tint = tint) }
}

/** Without Premium: where my partner is, and the way to the song (mockup `together-free`). */
@Composable
private fun ByHand(
    ui: ListenUi,
    actions: ListenActions,
) {
    Text(
        stringResource(R.string.listen_here, ui.people.partnerName),
        Modifier.padding(top = FloveTheme.spacing.s2),
        style = FloveTheme.type.caption,
        color = FloveTheme.colors.text2,
    )
    WideButton(R.string.play_in_spotify, actions.onOpenSpotify, FloveIcons.ExternalLink, top = FloveTheme.spacing.s4)
    WideButton(R.string.live_heart, actions.onHeart, FloveIcons.Heart, FloveButtonVariant.Soft)
}

/** The song after this one, and the way past the current one. */
@Composable
private fun NextUp(
    session: ListenSession,
    actions: ListenActions,
) {
    val c = FloveTheme.colors
    val next = session.queue.firstOrNull()?.playable
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = FloveTheme.spacing.s4)
            .clip(RoundedCornerShape(FloveTheme.radii.xl))
            .background(c.fillFaint)
            .clickable(role = Role.Button, onClick = actions.onQueue)
            .defaultMinSize(minHeight = FloveTheme.sizes.touch)
            .padding(start = FloveTheme.spacing.s3, end = FloveTheme.spacing.s1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        if (next != null) SongCover(next.art, size = FloveTheme.spacing.s8)
        Text(
            if (next != null) {
                stringResource(R.string.listen_next_is, next.titleText())
            } else {
                stringResource(R.string.listen_next_none)
            },
            Modifier.weight(1f),
            style = FloveTheme.type.small,
            color = c.text2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (next != null) {
            FloveIconButton(FloveIcons.SkipForward, stringResource(R.string.player_next), actions.onNext)
        } else {
            FloveIconButton(FloveIcons.Plus, stringResource(R.string.listen_add), actions.onQueue)
        }
    }
}

@Composable
private fun Footer(ui: ListenUi) {
    val lines =
        listOfNotNull(
            stringResource(R.string.listen_partner_by_hand, ui.people.partnerName).takeIf { ui.partnerStartsByHand },
            ui.otherZone?.let {
                stringResource(
                    R.string.song_two_clocks,
                    clockText(ui.now),
                    clockText(ui.now, it),
                    ui.people.partnerName,
                )
            },
        )
    lines.forEach {
        Text(
            it,
            Modifier.padding(top = FloveTheme.spacing.s3),
            style = FloveTheme.type.caption,
            color = FloveTheme.colors.text2,
            textAlign = TextAlign.Center,
        )
    }
}
