package com.hypergrapher.flove.feature.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.CardEyebrow
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.HeartFilled
import com.hypergrapher.flove.core.designsystem.SongCover
import com.hypergrapher.flove.core.designsystem.SoundBars
import com.hypergrapher.flove.core.designsystem.Turntable
import com.hypergrapher.flove.core.designsystem.cardHalo
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.CurrentSong
import com.hypergrapher.flove.core.model.music.MomentSong
import com.hypergrapher.flove.core.model.music.playable
import com.hypergrapher.flove.core.ui.songs.PlaySongButton
import com.hypergrapher.flove.core.ui.songs.SongQuote
import com.hypergrapher.flove.core.ui.songs.agoText
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.titleText

private const val GLOW_MS = 2400
private const val GLOW_PEAK = 1.8f
private const val SLIDE_MS = 700
private const val BOX_FILL = 0.09f
private const val BOX_LINE = 0.24f

/** The song each of us hears right now, as often as we like (mockups `moment…`). */
@Composable
fun MomentCard(
    state: HomeSongsUi,
    actions: HomeSongsActions,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val moving = animate && rememberAnimationsEnabled()
    val theirs = state.theirMoment
    val glow = remember { Animatable(1f) }
    if (state.fresh && moving) {
        LaunchedEffect(theirs?.setAt) {
            glow.snapTo(GLOW_PEAK)
            glow.animateTo(1f, tween(GLOW_MS))
        }
    }
    FloveCard(
        modifier
            .fillMaxWidth()
            .then(if (state.fresh) Modifier.cardHalo(c.teal, FloveTheme.radii.card) { glow.value } else Modifier),
        accent = c.teal,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardEyebrow(stringResource(R.string.moment_title), c.teal, Modifier.weight(1f))
                if (state.fresh) {
                    Text(
                        stringResource(com.hypergrapher.flove.core.ui.R.string.song_just_now),
                        style = FloveTheme.type.caption.copy(fontWeight = FontWeight.Bold),
                        color = ActivityType.Music.color,
                    )
                }
            }
            LiveLine(state, moving)
            when {
                theirs != null -> TheirMoment(state, theirs, actions, moving)
                state.myMoment == null && state.listening == null -> NobodyHears(state.people.partnerName, animate)
            }
            state.myMoment?.takeIf { state.added == null }?.let {
                MyMomentRow(state, it, divided = theirs != null, actions.onMine)
            }
            AddCurrent(state, actions, animate)
            if (state.iShow) TheySeeIt(state.people.partnerName, actions.onSharing)
        }
    }
}

@Composable
private fun NobodyHears(
    partner: String,
    animate: Boolean,
) = Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
        Text(stringResource(R.string.moment_none), style = FloveTheme.type.cardTitle, color = FloveTheme.colors.text)
        Text(
            stringResource(R.string.moment_none_text, partner),
            style = FloveTheme.type.small,
            color = FloveTheme.colors.text2,
        )
    }
    Turntable(size = FloveTheme.sizes.sceneCard, animate = animate)
}

@Composable
private fun TheirMoment(
    state: HomeSongsUi,
    song: MomentSong,
    actions: HomeSongsActions,
    moving: Boolean,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val live = state.listening?.takeIf { state.sameSong }
    val slide = remember(song.setAt) { Animatable(if (state.fresh && moving) 1f else 0f) }
    val slideFrom = spacing.s10
    LaunchedEffect(song.setAt) { slide.animateTo(0f, tween(SLIDE_MS)) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.s4)) {
        SongCover(
            song.art,
            Modifier.graphicsLayer {
                translationX = slide.value * slideFrom.toPx()
                alpha = 1f - slide.value
            },
            size = FloveTheme.sizes.songCoverCard,
        )
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                SongFace(state.people, mine = false)
                Text(
                    when {
                        live != null -> byLine(state.people, false, stringResource(R.string.live_now))

                        // "just now" already stands in the corner
                        state.fresh -> state.people.partnerName

                        else -> byLine(state.people, false, agoText(song.setAt, state.now))
                    },
                    style = FloveTheme.type.caption,
                    color = c.text2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                song.titleText(),
                style = FloveTheme.type.cardTitle,
                color = c.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            song.artist?.let {
                Text(it, style = FloveTheme.type.small, color = c.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (live != null) LiveBar(live, state.now, moving)
        }
        if (live == null) PlaySongButton(song.playable())
    }
    if (live != null) JoinThem(live, actions.onHeart)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
        Box(Modifier.weight(1f)) { song.note?.let { SongQuote(it) } }
        FloveIconButton(
            if (song.kept) FloveIcons.HeartFilled else FloveIcons.Heart,
            stringResource(if (song.kept) R.string.moment_is_kept_cd else R.string.moment_keep_cd),
            actions.onKeep,
            filled = true,
            tint = if (song.kept) c.rose else c.text,
            enabled = !song.kept,
        )
    }
}

/** "Deniz sees Night Bus Home": a tap changes it, adds a line or takes it off. */
@Composable
private fun MyMomentRow(
    state: HomeSongsUi,
    song: MomentSong,
    divided: Boolean,
    onClick: () -> Unit,
) = Column {
    val c = FloveTheme.colors
    if (divided) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = FloveTheme.sizes.touch),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        SongFace(state.people, mine = true)
        Text(
            withBold(stringResource(R.string.moment_partner_sees, state.people.partnerName, BOLD), song.titleText()),
            Modifier.weight(1f),
            style = FloveTheme.type.small,
            color = c.text2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(agoText(song.setAt, state.now), style = FloveTheme.type.caption, color = c.text3, maxLines = 1)
        Icon(FloveIcons.ChevronRight, null, Modifier.size(FloveTheme.spacing.s4), tint = c.text3)
    }
}

/** Stands for the bold part while the sentence comes out of the resources. */
private const val BOLD = "\u0001"

@Composable
private fun withBold(
    sentence: String,
    bold: String,
) = buildAnnotatedString {
    append(sentence.substringBefore(BOLD))
    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = FloveTheme.colors.text)) { append(bold) }
    append(sentence.substringAfter(BOLD, ""))
}

/** What Spotify plays, the one button of the card, and the way to any other song. */
@Composable
private fun AddCurrent(
    state: HomeSongsUi,
    actions: HomeSongsActions,
    animate: Boolean,
) {
    val current = state.current
    val added = state.added
    state.momentError?.let {
        Text(stringResource(it.text()), style = FloveTheme.type.small, color = FloveTheme.colors.error)
    }
    when {
        !state.spotify.installed && added == null && current?.playing != true -> {
            FloveButton(
                stringResource(R.string.pick_a_song),
                actions.onPickMoment,
                Modifier.fillMaxWidth(),
                leadingIcon = FloveIcons.Music,
            )
            return
        }

        added != null -> {
            NowPlaying(stringResource(R.string.moment_up, state.people.partnerName), added.song, start = { UpMark() }) {
                FloveButton(
                    stringResource(R.string.moment_undo),
                    actions.onUndo,
                    variant = FloveButtonVariant.Ghost,
                    size = FloveButtonSize.Small,
                )
            }
        }

        current != null && current.playing && state.currentIsUp -> {
            NowPlaying(
                stringResource(R.string.moment_up, state.people.partnerName),
                current,
                start = { SoundBars(animate = animate) },
            )
        }

        else -> {
            if (current != null && current.playing) {
                NowPlaying(
                    stringResource(
                        if (current.elsewhere) R.string.moment_playing_elsewhere else R.string.moment_playing,
                    ),
                    current,
                    start = { SoundBars(animate = animate) },
                )
            }
            FloveButton(
                stringResource(R.string.moment_add_current),
                actions.onAddCurrent,
                Modifier.fillMaxWidth(),
                leadingIcon = FloveIcons.Plus,
                loading = state.busy,
            )
        }
    }
    FloveButton(
        stringResource(R.string.moment_pick_other),
        actions.onPickMoment,
        Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Ghost,
        size = FloveButtonSize.Small,
    )
}

@Composable
private fun UpMark() =
    Icon(FloveIcons.Check, null, Modifier.size(FloveTheme.spacing.s5), tint = ActivityType.Music.color)

@Composable
private fun NowPlaying(
    label: String,
    song: CurrentSong,
    start: @Composable () -> Unit,
    end: (@Composable RowScope.() -> Unit)? = null,
) = SongStrip(label, song.title, song.artist, start, end = end)

/** The green strip: a small line, then the song. */
@Composable
internal fun SongStrip(
    label: String,
    title: String,
    artist: String?,
    start: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    end: (@Composable RowScope.() -> Unit)? = null,
) {
    val green = ActivityType.Music.color
    val shape = RoundedCornerShape(FloveTheme.radii.tile)
    val c = FloveTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(green.copy(alpha = BOX_FILL))
            .border(1.dp, green.copy(alpha = BOX_LINE), shape)
            .padding(horizontal = FloveTheme.spacing.s3, vertical = FloveTheme.spacing.s2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        start()
        Column(Modifier.weight(1f)) {
            Text(label, style = FloveTheme.type.caption, color = c.text2)
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = c.text)) { append(title) }
                    artist?.let { append(" \u00b7 $it") }
                },
                style = FloveTheme.type.small,
                color = c.text2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        end?.invoke(this)
    }
}
