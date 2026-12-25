package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.hypergrapher.flove.core.designsystem.CardEyebrow
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.SongRow
import com.hypergrapher.flove.core.designsystem.Turntable
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.playable
import com.hypergrapher.flove.core.ui.songs.PlaySongButton
import com.hypergrapher.flove.core.ui.songs.SongQuote
import com.hypergrapher.flove.core.ui.songs.SongReactions
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.clockText
import com.hypergrapher.flove.core.ui.songs.label
import com.hypergrapher.flove.core.ui.songs.titleText
import java.time.Duration

/** One song a day each (mockups `home`, `home-partner`, `home-none`). */
@Composable
fun TodaySongCard(
    state: HomeSongsUi,
    actions: HomeSongsActions,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val green = ActivityType.Music.color
    FloveCard(modifier.fillMaxWidth(), accent = green) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardEyebrow(stringResource(R.string.today_title), green, Modifier.weight(1f))
                Text(
                    stringResource(R.string.songs_title),
                    Modifier
                        .clickable(role = Role.Button, onClick = actions.onOpenSongs)
                        .padding(start = spacing.s3, top = spacing.s2, bottom = spacing.s2),
                    style = FloveTheme.type.small.copy(fontWeight = FontWeight.SemiBold),
                    color = c.violet2,
                )
            }
            if (state.theirs == null && state.mine == null) {
                NobodyYet(state.people.partnerName, actions.onPickToday, animate)
            }
            state.theirs?.let { TheirPick(state, it, actions) }
            state.mine?.let { MyPick(state, it, actions) }
            if (state.mine == null && state.theirs != null) {
                FloveButton(
                    stringResource(R.string.today_pick_yours, state.people.partnerName),
                    actions.onPickToday,
                    Modifier.fillMaxWidth(),
                    variant = FloveButtonVariant.Soft,
                    leadingIcon = FloveIcons.Music,
                )
            }
            state.todayError?.let { Text(stringResource(it.text()), style = FloveTheme.type.small, color = c.error) }
        }
    }
}

@Composable
private fun NobodyYet(
    partner: String,
    onPick: () -> Unit,
    animate: Boolean,
) = Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
        Text(stringResource(R.string.today_none), style = FloveTheme.type.cardTitle, color = FloveTheme.colors.text)
        Text(
            stringResource(R.string.today_none_text, partner),
            style = FloveTheme.type.small,
            color = FloveTheme.colors.text2,
        )
        FloveButton(
            stringResource(R.string.pick_a_song),
            onPick,
            Modifier.padding(top = FloveTheme.spacing.s2),
            size = FloveButtonSize.Small,
        )
    }
    Turntable(size = FloveTheme.sizes.sceneCard, animate = animate)
}

@Composable
private fun TheirPick(
    state: HomeSongsUi,
    song: Song,
    actions: HomeSongsActions,
) = Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
    PickRow(state, song, mine = false, actions)
    song.note?.let { SongQuote(it) }
    SongReactions(state.people.myId?.let { song.reactions[it] }, actions.onReact)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MyPick(
    state: HomeSongsUi,
    song: Song,
    actions: HomeSongsActions,
) = Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
    PickRow(state, song, mine = true, actions)
    song.note?.let { SongQuote(it) }
    val theirs =
        song.reactions.entries
            .firstOrNull { it.key != state.people.myId }
            ?.value
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (theirs != null) TheirReaction(state.people.partnerName, theirs)
        state.nextPick?.let {
            Text(nextPickText(it), style = FloveTheme.type.caption, color = FloveTheme.colors.text3)
        }
    }
}

@Composable
private fun nextPickText(left: Duration): String =
    if (left.toHours() > 0) {
        stringResource(R.string.today_next_hours, left.toHours().toInt())
    } else {
        stringResource(R.string.today_next_minutes, left.toMinutes().toInt().coerceAtLeast(1))
    }

@Composable
private fun PickRow(
    state: HomeSongsUi,
    song: Song,
    mine: Boolean,
    actions: HomeSongsActions,
) = SongRow(
    song.art,
    song.titleText(),
    artist = song.artist,
    source = song.ref.service.label(),
    by = byLine(state.people, mine, clockText(song.createdAt)),
    face = { SongFace(state.people, mine) },
    edge = if (mine) FloveTheme.colors.violet2 else FloveTheme.colors.rose,
    onClick = { actions.onOpenSong(song.id) },
    end = { PlaySongButton(song.playable()) },
)
