package com.hypergrapher.flove.feature.songgames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloatingHearts
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.GradientText
import com.hypergrapher.flove.core.designsystem.HeartBurst
import com.hypergrapher.flove.core.designsystem.SongRow
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.games.FaceResult
import com.hypergrapher.flove.core.designsystem.games.MyFace
import com.hypergrapher.flove.core.designsystem.games.PartnerFace
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.music.WhoAnswer
import com.hypergrapher.flove.core.model.music.WhoQuestion
import com.hypergrapher.flove.core.model.music.WhoRound
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.songs.SongQuote
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.titleText

private const val KNOW_WELL = 7

/** How we both did, song by song, with the lines written back then (mockup `who-result`). */
@Composable
internal fun WhoResultPage(
    state: WhoRoundUi,
    round: WhoRound,
    actions: WhoRoundActions,
) {
    val people = state.people
    val both = !round.open(people.partnerId)
    val haptics = LocalHapticFeedback.current
    var burst by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(state.justPlayed) {
        if (state.justPlayed && burst == 0) {
            burst = 1
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    val playable = round.questions.any { it.card.spotifyRef != null }
    Box {
        SongGamePage(
            stringResource(R.string.who_title),
            actions.onBack,
            glow = if (both) FloveTheme.colors.mint else FloveTheme.colors.violet,
            footer =
                if (!playable) {
                    null
                } else {
                    {
                        FloveButton(
                            stringResource(R.string.who_play_five),
                            actions.onPlayAll,
                            Modifier.fillMaxWidth(),
                            variant = FloveButtonVariant.Tonal,
                            size = FloveButtonSize.Large,
                            leadingIcon = FloveIcons.Play,
                        )
                    }
                },
        ) {
            Headline(state, round, both, burst)
            round.questions.forEachIndexed { i, question ->
                AnswerRow(people, round, question, Modifier.cardIn(i + 1))
            }
            round.questions.filter { it.note != null }.forEach { Note(people, it) }
        }
        if (both && state.justPlayed) FloatingHearts(Modifier.fillMaxWidth().height(FloveTheme.sizes.songScene))
    }
}

@Composable
private fun Headline(
    state: WhoRoundUi,
    round: WhoRound,
    both: Boolean,
    burst: Int,
) {
    val people = state.people
    val mine = round.people(people.myId)
    val theirs = round.people(people.partnerId)
    Box(contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1),
        ) {
            GradientText(
                when {
                    !both -> stringResource(R.string.who_you_got, mine)
                    mine + theirs >= KNOW_WELL -> stringResource(R.string.who_know)
                    else -> stringResource(R.string.who_surprised)
                },
                Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
                style = FloveTheme.type.title.copy(textAlign = TextAlign.Center),
            )
            if (both) {
                Line(stringResource(R.string.who_score, mine, people.partner, theirs))
                Line(
                    stringResource(
                        R.string.who_months,
                        round.months(people.myId),
                        people.partner,
                        round.months(people.partnerId),
                    ),
                )
            } else {
                Line(stringResource(R.string.who_months_mine, round.months(people.myId)))
                Line(stringResource(R.string.who_waiting, people.partner))
            }
        }
        HeartBurst(burst, Modifier.matchParentSize())
    }
}

@Composable
private fun Line(text: String) =
    Text(text, style = FloveTheme.type.small, color = FloveTheme.colors.text2, textAlign = TextAlign.Center)

/** One song: who really sent it and when, and which of us knew. */
@Composable
private fun AnswerRow(
    people: GamePeople,
    round: WhoRound,
    question: WhoQuestion,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val mine = question.sharedBy == people.myId
    val sender = if (mine) stringResource(R.string.who_you) else people.partner
    SongRow(
        question.card.art,
        question.card.titleText(),
        modifier,
        artist = question.card.artist,
        by = stringResource(R.string.who_by, sender, monthText(question.month, question.months)),
        face = { if (mine) MyFace(people.faces, AvatarSize.Xs) else PartnerFace(people.faces, AvatarSize.Xs) },
        edge = if (mine) c.violet2 else c.rose,
        end = {
            Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
                Result(people, question, round.answer(people.myId, question), true)
                if (!round.open(people.partnerId)) {
                    Result(people, question, round.answer(people.partnerId, question), false)
                }
            }
        },
    )
}

@Composable
private fun Result(
    people: GamePeople,
    question: WhoQuestion,
    answer: WhoAnswer?,
    mine: Boolean,
) {
    val right = question.rightWho(answer)
    FaceResult(
        people.faces,
        mine,
        right,
        if (mine) {
            stringResource(if (right) R.string.who_right_cd else R.string.who_wrong_cd)
        } else {
            stringResource(if (right) R.string.who_partner_right_cd else R.string.who_partner_wrong_cd, people.partner)
        },
    )
}

@Composable
private fun Note(
    people: GamePeople,
    question: WhoQuestion,
) {
    val c = FloveTheme.colors
    val mine = question.sharedBy == people.myId
    val title = question.card.titleText()
    FloveCard(Modifier.fillMaxWidth(), accent = if (mine) c.violet2 else c.rose, edge = true) {
        Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
            SongQuote(question.note.orEmpty())
            Text(
                if (mine) {
                    stringResource(R.string.who_note_you, title)
                } else {
                    stringResource(R.string.who_note_partner, people.partner, title)
                },
                style = FloveTheme.type.small,
                color = c.text2,
            )
        }
    }
}
