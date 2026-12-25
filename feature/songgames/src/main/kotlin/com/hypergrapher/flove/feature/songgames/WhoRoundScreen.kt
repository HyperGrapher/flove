package com.hypergrapher.flove.feature.songgames

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.common.getOrNull
import com.hypergrapher.flove.core.data.PlayResult
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.PlayingCover
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SoundBars
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.games.FacePicker
import com.hypergrapher.flove.core.designsystem.games.SegmentProgress
import com.hypergrapher.flove.core.designsystem.games.WHO_ME
import com.hypergrapher.flove.core.designsystem.games.WHO_PARTNER
import com.hypergrapher.flove.core.designsystem.rememberSongTone
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.WhoQuestion
import com.hypergrapher.flove.core.model.music.WhoRound
import com.hypergrapher.flove.core.model.music.playable
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.titleText
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class WhoRoundActions(
    val onBack: () -> Unit = {},
    val onListen: () -> Unit = {},
    val onWho: (String) -> Unit = {},
    val onMonth: (LocalDate) -> Unit = {},
    val onNext: () -> Unit = {},
    val onPlayAll: () -> Unit = {},
)

/** One round of "Who sent it?" (mockups `who`, `who-covers`, `who-result`). */
@Composable
internal fun WhoRoundRoute(
    roundId: String,
    routes: SongGameRoutes,
    viewModel: WhoRoundViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val player = LocalSongPlayer.current
    LaunchedEffect(roundId) { viewModel.start(roundId) }
    LaunchedEffect(state.playback.problem) {
        if (state.playback.problem == PlayResult.ConnectFirst) player.actions.onOfferConnect(null)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onStop() }
    BackHandler(enabled = state.asking && state.index > 0) { viewModel.previous() }
    WhoRoundContent(
        state,
        WhoRoundActions(
            onBack = routes.onBack,
            onListen = viewModel::listen,
            onWho = { who -> viewModel.pick { it.copy(who = who) } },
            onMonth = { month -> viewModel.pick { it.copy(month = month) } },
            onNext = viewModel::next,
            onPlayAll = {
                val songs =
                    state.round
                        ?.questions
                        .orEmpty()
                        .map { it.card.playable(it.songId) }
                player.actions.onPlayAll(songs)
            },
        ),
    )
}

@Composable
fun WhoRoundContent(
    state: WhoRoundUi,
    actions: WhoRoundActions,
) {
    val round = state.round
    val question = state.question
    when {
        round != null && state.asking && question != null -> {
            QuestionPage(state, round, question, actions)
        }

        round != null && state.people.myId.isNotEmpty() -> {
            WhoResultPage(state, round, actions)
        }

        else -> {
            SongGamePage(stringResource(R.string.who_title), actions.onBack) {
                if (state.gone) {
                    EmptyState(
                        stringResource(R.string.guess_gone_title),
                        stringResource(R.string.who_gone_body),
                        image = { SceneArt(Scene.WhoSent, size = FloveTheme.sizes.sceneCard, animate = false) },
                    )
                } else {
                    state.notice?.let { ProblemText(it.text(state.people.partner)) }
                }
            }
        }
    }
}

@Composable
private fun QuestionPage(
    state: WhoRoundUi,
    round: WhoRound,
    question: WhoQuestion,
    actions: WhoRoundActions,
) {
    val art = question.card.art
    val tone = rememberSongTone(art)
    val total = round.questions.size
    SongGamePage(
        stringResource(R.string.who_title),
        actions.onBack,
        subtitle = stringResource(R.string.who_of, state.index + 1, total),
        glow = tone,
        footer = {
            state.notice?.let { ProblemText(it.text(state.people.partner)) }
            FloveButton(
                stringResource(if (state.last) R.string.who_done else R.string.who_next),
                actions.onNext,
                Modifier.fillMaxWidth(),
                size = FloveButtonSize.Large,
                enabled = state.pick.answer != null,
                loading = state.sending,
            )
        },
    ) {
        SegmentProgress(
            state.index,
            total,
            FloveTheme.colors.rose,
            stringResource(R.string.who_of, state.index + 1, total),
        )
        // the next song slides in from the right, the one before from the left
        AnimatedContent(
            state.index,
            transitionSpec = {
                val way = if (targetState > initialState) 1 else -1
                (fadeIn() + slideInHorizontally { way * it / SLIDE }) togetherWith
                    (fadeOut() + slideOutHorizontally { -way * it / SLIDE })
            },
            label = "question",
        ) { index ->
            round.questions.getOrNull(index)?.let {
                Question(state, it, state.answers[it.songId] ?: WhoPick(), actions)
            }
        }
    }
}

private const val SLIDE = 5
private const val SHORT = 700

@Composable
private fun Question(
    state: WhoRoundUi,
    question: WhoQuestion,
    pick: WhoPick,
    actions: WhoRoundActions,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val card = question.card
    val playing = state.playback.isOn(question.songId) && !state.playback.loading
    val short = LocalConfiguration.current.screenHeightDp < SHORT
    Column(
        Modifier.fillMaxWidth().padding(top = spacing.s2),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.s3),
    ) {
        PlayingCover(
            card.art,
            playing,
            rememberSongTone(card.art),
            size = if (short) FloveTheme.sizes.sceneEmpty else FloveTheme.sizes.questionCover,
        )
        Column(
            Modifier.padding(top = spacing.s2).semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(card.titleText(), style = FloveTheme.type.title, color = c.text, textAlign = TextAlign.Center)
            card.artist?.let { Text(it, style = FloveTheme.type.small, color = c.text2, textAlign = TextAlign.Center) }
        }
        if (card.spotifyRef != null && (state.way == PlayWay.Here || state.way == PlayWay.Connect)) {
            PlayLine(playing, state.playback.isOn(question.songId), actions.onListen)
        }
        Ask(R.string.who_q)
        FacePicker(
            state.people.faces,
            stringResource(R.string.who_you),
            state.people.partner,
            when (pick.who) {
                null -> null
                state.people.myId -> WHO_ME
                else -> WHO_PARTNER
            },
            { actions.onWho(if (it == WHO_ME) state.people.myId else state.people.partnerId) },
            ActivityType.Music.color,
            Modifier.padding(top = spacing.s2),
        )
        Ask(R.string.who_when)
        FlowRow(
            Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(spacing.s2, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(spacing.s2),
        ) {
            question.months.forEach { month ->
                FloveChip(monthText(month, question.months), pick.month == month, { actions.onMonth(month) })
            }
        }
    }
}

@Composable
private fun Ask(text: Int) =
    Text(
        stringResource(text),
        Modifier.padding(top = FloveTheme.spacing.s2).semantics { heading() },
        style = FloveTheme.type.heading,
        color = FloveTheme.colors.text,
        textAlign = TextAlign.Center,
    )

/** "Playing in Spotify" with its bars, or the way to hear it again. */
@Composable
private fun PlayLine(
    playing: Boolean,
    on: Boolean,
    onListen: () -> Unit,
) {
    if (playing) {
        Row(
            Modifier
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.clip_listen_stop),
                    onClick = onListen,
                ).heightIn(min = FloveTheme.sizes.touch)
                .padding(horizontal = FloveTheme.spacing.s3),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        ) {
            SoundBars()
            Text(
                stringResource(R.string.who_playing),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.text2,
            )
        }
    } else {
        FloveButton(
            stringResource(R.string.who_hear),
            onListen,
            variant = FloveButtonVariant.Ghost,
            size = FloveButtonSize.Small,
            leadingIcon = FloveIcons.Play,
            loading = on,
        )
    }
}

/** A month by its name, with the year when the choices are from more than one. */
@Composable
internal fun monthText(
    month: LocalDate,
    among: List<LocalDate>,
): String {
    val locale = LocalConfiguration.current.locales[0]
    val years = among.any { it.year != month.year }
    return remember(month, years, locale) {
        DateTimeFormatter.ofPattern(if (years) "LLL yyyy" else "LLLL", locale).format(month)
    }
}
