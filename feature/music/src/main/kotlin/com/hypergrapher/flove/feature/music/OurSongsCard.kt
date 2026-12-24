package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.SongCover
import com.hypergrapher.flove.core.designsystem.Turntable
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.dayText
import java.time.ZoneId

private const val COVERS = 4

/** The wide card on top of "Our space" (mockup `us`), with its view model. */
@Composable
fun OurSongsCard(
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OurSongsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    OurSongsCardContent(state, onOpen, modifier)
}

@Composable
fun OurSongsCardContent(
    state: OurSongsUi,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val newest = state.months.flatMap { it.second }.take(COVERS)
    FloveCard(modifier.fillMaxWidth(), accent = ActivityType.Music.color, onClick = onOpen) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.songs_title), style = FloveTheme.type.cardTitle, color = c.text)
                Text(cardLine(state, newest.firstOrNull()), style = FloveTheme.type.small, color = c.text2)
                if (newest.isNotEmpty()) {
                    Row(
                        Modifier.padding(top = FloveTheme.spacing.s3),
                        horizontalArrangement = Arrangement.spacedBy(-FloveTheme.spacing.s2),
                    ) {
                        newest.forEach { song ->
                            SongCover(
                                song.art,
                                Modifier.border(2.dp, c.card, RoundedCornerShape(FloveTheme.radii.sm)),
                                size = FloveTheme.spacing.s10,
                            )
                        }
                    }
                }
            }
            Turntable(size = FloveTheme.sizes.sceneCard)
        }
    }
}

/** "23 songs · Deniz sent one today". */
@Composable
private fun cardLine(
    state: OurSongsUi,
    last: Song?,
): String {
    if (last == null) return stringResource(R.string.songs_card_none)
    val count = pluralStringResource(R.plurals.songs_count, state.count, state.count)
    val zone = ZoneId.systemDefault()
    val today = last.createdAt.atZone(zone).toLocalDate() == state.now.atZone(zone).toLocalDate()
    val who =
        if (last.sharedBy == state.people.myId) {
            stringResource(R.string.songs_card_me, dayText(last.createdAt, state.now))
        } else {
            stringResource(R.string.songs_card_partner, state.people.partnerName, dayText(last.createdAt, state.now))
        }
    return if (today) stringResource(R.string.songs_by, count, who) else count
}
