package com.hypergrapher.flove.core.ui.songs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.HeartFilled
import com.hypergrapher.flove.core.designsystem.pressScale
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.ui.R

/** The three answers to the partner's song. A tap on mine takes it back. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SongReactions(
    mine: SongReaction?,
    onReact: (SongReaction?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        SongReaction.entries.forEach { reaction ->
            val on = reaction == mine
            val interaction = remember { MutableInteractionSource() }
            val tint = if (on) c.roseText else c.text2
            val icon = if (on && reaction == SongReaction.Love) FloveIcons.HeartFilled else reaction.icon
            Row(
                Modifier
                    .pressScale(interaction)
                    .clip(CircleShape)
                    .background(if (on) c.roseSoft else c.fillSoft)
                    .border(1.dp, if (on) c.roseLine else c.line2, CircleShape)
                    .selectable(on, interaction, indication = null, role = Role.RadioButton) {
                        onReact(if (on) null else reaction)
                    }.heightIn(min = 40.dp)
                    .padding(horizontal = FloveTheme.spacing.s3),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(icon, null, Modifier.size(16.dp), tint = tint)
                Text(reaction.label(), style = FloveTheme.type.pill, color = tint, maxLines = 1)
            }
        }
    }
}

/** The line that somebody sent with a song. */
@Composable
fun SongQuote(
    note: String,
    modifier: Modifier = Modifier,
) = Text(
    stringResource(R.string.song_quote, note),
    modifier,
    style = FloveTheme.type.body,
    color = FloveTheme.colors.text,
)

/** The round arrow that opens a song in its app, where Spotify can't be asked to play it (see [PlaySongButton]). */
@Composable
fun OpenSongButton(
    song: SongRef,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    FloveIconButton(
        FloveIcons.ExternalLink,
        contentDescription = stringResource(R.string.song_open, song.service.label()),
        onClick = { SongApps.open(context, song) },
        modifier = modifier,
        filled = true,
    )
}
