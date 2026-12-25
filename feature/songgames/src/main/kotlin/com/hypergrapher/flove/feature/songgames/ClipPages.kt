package com.hypergrapher.flove.feature.songgames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.data.PlayResult
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.MysteryRecord
import com.hypergrapher.flove.core.designsystem.PlayingCover
import com.hypergrapher.flove.core.designsystem.SoundBars
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.rememberSongTone
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.ClipRules
import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.songs.HumButton
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.rememberHeard
import com.hypergrapher.flove.core.ui.songs.timeText

/** A song without a name: the record turns, and everything that helps stands around it (mockup `guess-play`). */
@Composable
internal fun ClipGuessPage(
    state: GuessUi,
    round: GuessRound,
    actions: GuessActions,
) = SongGamePage(round.fromPartner(state.people.partner), actions.onBack, glow = ActivityType.Music.color) {
    val sizes = FloveTheme.sizes
    val sounding = state.playback.of(round.id)
    val heard = rememberHeard(sounding)
    val playing = sounding.on && !sounding.loading
    MysteryRecord(
        playing,
        { if (playing) heard() else 0f },
        Modifier.cardIn(),
        size = if (LocalConfiguration.current.screenHeightDp < SHORT) sizes.songScene else sizes.recordPlayer,
    )
    val way = LocalSongPlayer.current.playback.way
    val canHear = way == PlayWay.Here || way == PlayWay.Connect
    when {
        !canHear -> {
            KindNote(
                AnnotatedString(stringResource(R.string.clip_cant_hear, state.people.partner)),
                FloveIcons.Headphones,
            )
        }

        else -> {
            HumButton(sounding, actions.onListen, big = true)
            Text(
                if (sounding.failed && state.problem is PlayResult.Failed) {
                    stringResource(R.string.guess_listen_failed)
                } else {
                    stringResource(R.string.clip_listen, (round.clipLengthMs / SECOND_MS).toInt())
                },
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = FloveTheme.type.small,
                color = FloveTheme.colors.text2,
                textAlign = TextAlign.Center,
            )
        }
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        if (canHear && round.extraUsed < ClipRules.EXTRA_MAX) {
            FloveButton(
                stringResource(R.string.clip_more),
                actions.onMore,
                variant = FloveButtonVariant.Tonal,
                size = FloveButtonSize.Small,
                leadingIcon = FloveIcons.Plus,
                loading = state.busy == GuessBusy.More,
            )
        }
        if (round.hasHint && round.hint == null) HintButton(state, actions.onHint)
    }
    OpenHint(round)
    GuessForm(state, actions)
    Text(
        stringResource(R.string.clip_no_peeking),
        style = FloveTheme.type.caption,
        color = FloveTheme.colors.text3,
        textAlign = TextAlign.Center,
    )
}

private const val SHORT = 700
private const val SECOND_MS = 1000

/** The cover of the song that was guessed; its record comes out while it plays. */
@Composable
internal fun RoundCover(
    state: GuessUi,
    round: GuessRound,
    small: Boolean = false,
) {
    val card = round.card ?: return
    val art = card.art
    val sounding = state.playback.of(round.id)
    PlayingCover(
        art,
        playing = (sounding.on && !sounding.loading) || LocalSongPlayer.current.playback.isPlaying(card),
        tone = rememberSongTone(art),
        modifier = Modifier.cardIn(),
        size = if (small) FloveTheme.sizes.sceneEmpty else FloveTheme.sizes.questionCover,
    )
}

/** The seconds I chose, once more. */
@Composable
internal fun ClipAgain(
    state: GuessUi,
    round: GuessRound,
    onListen: () -> Unit,
) {
    if (round.card?.spotifyId == null) return
    val sounding = state.playback.of(round.id)
    val c = FloveTheme.colors
    FloveCard(Modifier.fillMaxWidth(), padding = FloveTheme.spacing.s3) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            HumButton(sounding, onListen)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.clip_your_seconds), style = FloveTheme.type.body, color = c.text)
                Text(
                    stringResource(
                        R.string.clip_from_to,
                        timeText(round.startMs),
                        timeText(round.startMs + round.clipLengthMs),
                    ),
                    style = FloveTheme.type.small,
                    color = c.text2,
                )
            }
            if (sounding.on && !sounding.loading) SoundBars()
        }
    }
}
