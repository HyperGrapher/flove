package com.hypergrapher.flove.feature.music

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.ProgressBar
import com.hypergrapher.flove.core.designsystem.SoundBars
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.music.Listening
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.timeText
import com.hypergrapher.flove.core.ui.songs.titleText
import kotlinx.coroutines.delay
import java.time.Instant

private const val SECOND_MS = 1_000L

/** "Deniz is listening to Blue Kitchen", on top of the song they chose (mockup `now`). It comes and goes by itself. */
@Composable
internal fun LiveLine(
    state: HomeSongsUi,
    moving: Boolean,
) {
    val live = state.listening?.takeIf { !state.sameSong }
    // the song stays in the line while it closes
    var last by remember { mutableStateOf(live) }
    if (live != null) last = live
    AnimatedVisibility(live != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        val shown = last ?: return@AnimatedVisibility
        val player = LocalSongPlayer.current
        Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
            SongStrip(
                stringResource(R.string.live_line, state.people.partnerName),
                shown.song.titleText(),
                artist = null,
                start = { SoundBars(animate = moving) },
            ) {
                FloveButton(
                    stringResource(R.string.live_join),
                    { player.actions.onJoin(shown) },
                    variant = FloveButtonVariant.Tonal,
                    size = FloveButtonSize.Small,
                    leadingIcon = FloveIcons.Headphones,
                    loading = player.starting == shown.song.ref,
                )
            }
            HearItTogether(shown)
        }
    }
}

/** Where the song is for my partner. Between two looks at Spotify it moves on by itself. */
@Composable
internal fun LiveBar(
    live: Listening,
    at: Instant,
    moving: Boolean,
) {
    val now = LocalSongPlayer.current.now
    var position by remember(live) { mutableLongStateOf(live.positionAt(at)) }
    if (moving) {
        LaunchedEffect(live) {
            while (true) {
                position = live.positionAt(now())
                delay(SECOND_MS)
            }
        }
    }
    val length = live.song.track.durationMs ?: return
    val style = FloveTheme.type.caption
    val c = FloveTheme.colors
    val spoken = stringResource(R.string.live_position_cd, timeText(position), timeText(length))
    Column(
        Modifier.padding(top = FloveTheme.spacing.s2).clearAndSetSemantics { contentDescription = spoken },
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1),
    ) {
        ProgressBar(position / length.toFloat())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(timeText(position), style = style, color = c.text2)
            Text(timeText(length), style = style, color = c.text2)
        }
    }
}

/** Not only the same song, but in step, pause and next included: my partner is asked first. */
@Composable
private fun HearItTogether(live: Listening) {
    val listen = LocalListen.current
    val now = LocalSongPlayer.current.now
    if (listen.running) return
    FloveButton(
        stringResource(R.string.listen_title),
        {
            val song = PlayableSong(live.song.ref, track = live.song.track)
            listen.onInvite(song, live.positionAt(now()), false)
        },
        variant = FloveButtonVariant.Tonal,
        size = FloveButtonSize.Small,
        leadingIcon = FloveIcons.HeartHandshake,
        loading = listen.ui.busy,
    )
}

/** Their chosen song is the one that plays: listen along, or let them know (mockup `now-same`). */
@Composable
internal fun JoinThem(
    live: Listening,
    onHeart: () -> Unit,
) {
    val player = LocalSongPlayer.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        FloveButton(
            stringResource(R.string.live_join),
            { player.actions.onJoin(live) },
            size = FloveButtonSize.Small,
            leadingIcon = FloveIcons.Headphones,
            loading = player.starting == live.song.ref,
        )
        HearItTogether(live)
        FloveButton(
            stringResource(R.string.live_heart),
            onHeart,
            variant = FloveButtonVariant.Soft,
            size = FloveButtonSize.Small,
            leadingIcon = FloveIcons.Heart,
        )
    }
}

/** While my switch is on, my own Home says so. */
@Composable
internal fun TheySeeIt(
    partner: String,
    onClick: () -> Unit,
) = Row(
    Modifier
        .fillMaxWidth()
        .clickable(role = Role.Button, onClick = onClick)
        .defaultMinSize(minHeight = FloveTheme.sizes.touch),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
) {
    val c = FloveTheme.colors
    Icon(FloveIcons.Radio, null, Modifier.size(FloveTheme.spacing.s4), tint = c.text2)
    Text(
        stringResource(R.string.live_they_see, partner),
        Modifier.weight(1f),
        style = FloveTheme.type.caption,
        color = c.text2,
    )
    Icon(FloveIcons.ChevronRight, null, Modifier.size(FloveTheme.spacing.s4), tint = c.text3)
}
