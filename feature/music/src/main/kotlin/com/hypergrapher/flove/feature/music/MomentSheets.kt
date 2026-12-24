package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.SongRow
import com.hypergrapher.flove.core.designsystem.Turntable
import com.hypergrapher.flove.core.model.music.MomentSong
import com.hypergrapher.flove.core.model.music.SongRules
import com.hypergrapher.flove.core.ui.songs.agoText
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.label
import com.hypergrapher.flove.core.ui.songs.songArt
import com.hypergrapher.flove.core.ui.songs.titleText

data class SpotifyHintActions(
    val onAddAnyway: () -> Unit = {},
    val onOpenSpotify: () -> Unit = {},
    val onPick: () -> Unit = {},
)

/** Nothing plays right now (mockup `moment-idle`). */
@Composable
fun SpotifyQuiet(
    state: HomeSongsUi,
    actions: SpotifyHintActions,
    modifier: Modifier = Modifier,
) {
    val last = state.current
    val heard = state.spotify.song
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
        SheetTitle(
            stringResource(R.string.quiet_title),
            stringResource(if (last == null) R.string.quiet_text else R.string.quiet_last),
        )
        if (last != null && heard != null) {
            SongRow(
                songArt(last.ref, null),
                last.title,
                artist = last.artist,
                source =
                    stringResource(
                        R.string.songs_by,
                        last.ref.service.label(),
                        agoText(heard.startedAt, state.now),
                    ),
            )
            FloveButton(
                stringResource(R.string.quiet_add_anyway),
                actions.onAddAnyway,
                Modifier.fillMaxWidth(),
                leadingIcon = FloveIcons.Plus,
                loading = state.busy,
            )
        }
        FloveButton(
            stringResource(R.string.open_spotify),
            actions.onOpenSpotify,
            Modifier.fillMaxWidth(),
            variant = if (last == null) FloveButtonVariant.Primary else FloveButtonVariant.Tonal,
            leadingIcon = FloveIcons.ExternalLink,
        )
        FloveButton(
            stringResource(R.string.moment_pick_other),
            actions.onPick,
            Modifier.fillMaxWidth(),
            variant = FloveButtonVariant.Ghost,
        )
    }
}

/** Flove has never heard from Spotify: its one switch (mockup `moment-setup`). */
@Composable
fun SpotifySetup(
    actions: SpotifyHintActions,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        SheetTitle(stringResource(R.string.setup_title), stringResource(R.string.setup_text), Modifier.weight(1f))
        Turntable(size = FloveTheme.sizes.songCoverCard)
    }
    SheetSteps(
        listOf(
            stringResource(R.string.setup_step1) to stringResource(R.string.setup_step1_text),
            stringResource(R.string.setup_step2) to stringResource(R.string.setup_step2_text),
            stringResource(R.string.setup_step3) to stringResource(R.string.setup_step3_text),
        ),
    )
    FloveButton(
        stringResource(R.string.open_spotify),
        actions.onOpenSpotify,
        Modifier.fillMaxWidth(),
        leadingIcon = FloveIcons.ExternalLink,
    )
    FloveButton(
        stringResource(R.string.setup_pick_instead),
        actions.onPick,
        Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Ghost,
    )
}

/** My Song of the moment: a line for it, another song, or nothing. */
@Composable
fun MyMoment(
    state: HomeSongsUi,
    song: MomentSong,
    onSave: (String) -> Unit,
    onPick: () -> Unit,
    onTakeOff: () -> Unit,
) {
    var note by rememberSaveable { mutableStateOf(song.note.orEmpty()) }
    val partner = state.people.partnerName
    Column(
        Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4),
    ) {
        SheetTitle(stringResource(R.string.moment_mine_title), stringResource(R.string.moment_mine_text, partner))
        SongRow(song.art, song.titleText(), artist = song.artist, source = agoText(song.setAt, state.now))
        FloveTextField(
            note,
            { note = it.take(SongRules.NOTE_MAX) },
            stringResource(R.string.share_line, partner),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            singleLine = false,
        )
        state.momentError?.let {
            Text(stringResource(it.text()), style = FloveTheme.type.small, color = FloveTheme.colors.error)
        }
        FloveButton(
            stringResource(R.string.song_save),
            { onSave(note) },
            Modifier.fillMaxWidth(),
            enabled = note.trim() != song.note.orEmpty(),
            loading = state.busy,
        )
        FloveButton(
            stringResource(R.string.moment_pick_other),
            onPick,
            Modifier.fillMaxWidth(),
            variant = FloveButtonVariant.Tonal,
            leadingIcon = FloveIcons.Music,
        )
        FloveButton(
            stringResource(R.string.moment_take_off),
            onTakeOff,
            Modifier.fillMaxWidth(),
            variant = FloveButtonVariant.Ghost,
        )
    }
}
