package com.hypergrapher.flove.feature.songgames

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.data.PlayResult
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.Waveform
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.games.HintLine
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.PartnerFace
import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.RoundStage
import com.hypergrapher.flove.core.model.music.RoundVerdict
import com.hypergrapher.flove.core.model.music.playable
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.songs.HumButton
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.rememberHeard

data class GuessActions(
    val onBack: () -> Unit = {},
    val onListen: () -> Unit = {},
    val onHint: () -> Unit = {},
    val onType: (String) -> Unit = {},
    val onGuess: () -> Unit = {},
    val onGiveUp: () -> Unit = {},
    val onJudge: (RoundVerdict) -> Unit = {},
    val onKeep: () -> Unit = {},
    val onSwap: () -> Unit = {},
    /** 5 more seconds of a clip. */
    val onMore: () -> Unit = {},
    val onPlayWhole: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

/** One round, whatever it asks of me (mockups `hum-guess` to `hum-judge`). */
@Composable
internal fun GuessRoute(
    roundId: String,
    routes: SongGameRoutes,
    viewModel: GuessViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var deleting by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(roundId) { viewModel.start(roundId) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onStop() }
    val player = LocalSongPlayer.current
    LaunchedEffect(state.problem) {
        if (state.problem == PlayResult.ConnectFirst) player.actions.onOfferConnect(null)
    }
    // from before the first tap on Play until the guess is out, so nothing of Spotify's shows a title
    FullScreen(state.round?.isClip == true && state.stage == RoundStage.Guess)
    GuessContent(
        state,
        GuessActions(
            onBack = routes.onBack,
            onListen = viewModel::listen,
            onHint = viewModel::openHint,
            onType = viewModel::type,
            onGuess = viewModel::guess,
            onGiveUp = viewModel::giveUp,
            onJudge = viewModel::judge,
            onKeep = viewModel::save,
            onSwap = { if (state.round?.isClip == true) routes.onClip() else routes.onRecord(null, null) },
            onMore = viewModel::more,
            onPlayWhole = {
                viewModel.onStop()
                state.round?.card?.let { player.actions.onPlay(it.playable()) }
            },
            onDelete = { deleting = true },
        ),
    )
    if (deleting) {
        val clip = state.round?.isClip == true
        FloveBottomSheet(onDismiss = { if (state.busy == null) deleting = false }) {
            AskFirst(
                stringResource(if (clip) R.string.clip_delete_title else R.string.guess_delete_title),
                stringResource(if (clip) R.string.clip_delete_body else R.string.guess_delete_body),
                yes = stringResource(R.string.guess_delete_yes),
                no = stringResource(R.string.record_leave_no),
                onYes = {
                    viewModel.delete {
                        deleting = false
                        routes.onBack()
                    }
                },
                onNo = { deleting = false },
                busy = state.busy == GuessBusy.Delete,
                problem = state.notice?.text(),
            )
        }
    }
}

@Composable
fun GuessContent(
    state: GuessUi,
    actions: GuessActions,
) {
    val round = state.round
    when (round?.let { state.stage }) {
        RoundStage.Guess -> {
            if (round.isClip) ClipGuessPage(state, round, actions) else GuessPage(state, round, actions)
        }

        RoundStage.Wait -> {
            WaitPage(state, round, actions)
        }

        RoundStage.Judge -> {
            JudgePage(state, round, actions)
        }

        RoundStage.Asked, RoundStage.Result -> {
            ResultPage(state, round, actions)
        }

        null -> {
            SongGamePage("", actions.onBack) {
                if (state.gone) {
                    EmptyState(
                        stringResource(R.string.guess_gone_title),
                        stringResource(R.string.guess_gone_body),
                        image = { SceneArt(Scene.Hum, size = FloveTheme.sizes.sceneCard, animate = false) },
                    )
                } else {
                    state.notice?.let { ProblemText(it.text()) }
                }
            }
        }
    }
}

@Composable
internal fun GuessNotice.text(): String =
    stringResource(
        when (this) {
            GuessNotice.Offline -> R.string.guess_offline
            GuessNotice.Failed -> R.string.guess_failed
        },
    )

@Composable
private fun GuessPage(
    state: GuessUi,
    round: GuessRound,
    actions: GuessActions,
) = SongGamePage(stringResource(R.string.round_from_partner, state.people.partner), actions.onBack) {
    ListenCard(state, round, actions.onListen)
    HintLine(state, round, actions.onHint)
    GuessForm(state, actions)
}

/** One guess, or the way out. */
@Composable
internal fun GuessForm(
    state: GuessUi,
    actions: GuessActions,
) {
    FloveTextField(
        state.guess,
        actions.onType,
        stringResource(R.string.guess_field),
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s1),
        enabled = state.busy != GuessBusy.Guess && state.busy != GuessBusy.GiveUp,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { actions.onGuess() }),
    )
    state.notice?.let { ProblemText(it.text()) }
    FloveButton(
        stringResource(R.string.guess_send),
        actions.onGuess,
        Modifier.fillMaxWidth(),
        size = FloveButtonSize.Large,
        enabled = state.guess.isNotBlank() && state.busy != GuessBusy.GiveUp,
        loading = state.busy == GuessBusy.Guess,
    )
    FloveButton(
        stringResource(R.string.guess_no_idea),
        actions.onGiveUp,
        variant = FloveButtonVariant.Ghost,
        enabled = state.busy == null,
        loading = state.busy == GuessBusy.GiveUp,
    )
}

/** The hum on a night card: whose it is, its drawing and one big button. */
@Composable
private fun ListenCard(
    state: GuessUi,
    round: GuessRound,
    onListen: () -> Unit,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val sound = round.sound
    val sounding = state.playback.of(round.id)
    FloveCard(Modifier.fillMaxWidth().cardIn(), accent = c.rose, stars = true) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            PartnerFace(state.people.faces, AvatarSize.Lg)
            if (sound == null) {
                VoiceGone()
                return@Column
            }
            Waveform(sound.peaks, Modifier.padding(horizontal = spacing.s2), progress = rememberHeard(sounding))
            HumButton(sounding, onListen, big = true)
            Text(
                stringResource(if (sounding.failed) R.string.guess_listen_failed else R.string.guess_listen),
                Modifier.semantics { if (sounding.failed) liveRegion = LiveRegionMode.Polite },
                style = FloveTheme.type.small,
                color = c.text2,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun VoiceGone() =
    Text(
        stringResource(R.string.guess_voice_gone),
        style = FloveTheme.type.small,
        color = FloveTheme.colors.text2,
        textAlign = TextAlign.Center,
    )

/** The hint stays closed until it is wanted; its sender sees that it was opened. */
@Composable
private fun ColumnScope.HintLine(
    state: GuessUi,
    round: GuessRound,
    onHint: () -> Unit,
) {
    if (!round.hasHint) return
    if (round.hint == null) HintButton(state, onHint)
    OpenHint(round)
}

@Composable
internal fun HintButton(
    state: GuessUi,
    onHint: () -> Unit,
) = FloveButton(
    stringResource(R.string.guess_show_hint),
    onHint,
    variant = FloveButtonVariant.Tonal,
    size = FloveButtonSize.Small,
    leadingIcon = FloveIcons.Lightbulb,
    loading = state.busy == GuessBusy.Hint,
)

@Composable
internal fun ColumnScope.OpenHint(round: GuessRound) =
    AnimatedVisibility(round.hint != null, enter = fadeIn() + expandVertically()) {
        KindNote(
            AnnotatedString(stringResource(R.string.guess_hint, round.hint.orEmpty())),
            FloveIcons.Lightbulb,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
