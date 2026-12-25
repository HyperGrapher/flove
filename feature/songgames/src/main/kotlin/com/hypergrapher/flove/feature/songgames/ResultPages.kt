package com.hypergrapher.flove.feature.songgames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.hypergrapher.flove.core.designsystem.FloatingHearts
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.GradientText
import com.hypergrapher.flove.core.designsystem.HeartBurst
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.RoundStage
import com.hypergrapher.flove.core.model.music.RoundVerdict
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.songs.HumLine

/** My hum is with my partner, and nothing is asked of me. */
@Composable
internal fun WaitPage(
    state: GuessUi,
    round: GuessRound,
    actions: GuessActions,
) = SongGamePage(stringResource(R.string.hum_title), actions.onBack, glow = FloveTheme.colors.violet) {
    val partner = state.people.partner
    SceneArt(Scene.Hum, size = FloveTheme.sizes.sceneCard)
    Centered(stringResource(R.string.guess_wait_title, partner), FloveTheme.type.title)
    Quiet(stringResource(R.string.guess_wait_body))
    Named(stringResource(R.string.guess_you_hummed), round, small = true)
    Sound(state, round, actions.onListen)
    if (round.hintUsed) {
        FlovePill(stringResource(R.string.guess_hint_seen, partner), icon = FloveIcons.Lightbulb)
    }
    TakeBack(R.string.guess_take_back, actions.onDelete)
}

/** My partner's guess isn't the exact title, so I say whether it counts (mockup `hum-judge`). */
@Composable
internal fun JudgePage(
    state: GuessUi,
    round: GuessRound,
    actions: GuessActions,
) = SongGamePage(
    stringResource(R.string.guess_judge_title, state.people.partner),
    actions.onBack,
    glow = FloveTheme.colors.rose,
) {
    Named(stringResource(R.string.guess_you_hummed), round)
    Guess(state, round)
    Sound(state, round, actions.onListen)
    Centered(stringResource(R.string.guess_count_q), FloveTheme.type.heading, FloveTheme.spacing.s4)
    state.notice?.let { ProblemText(it.text()) }
    val busy = state.busy == GuessBusy.Judge
    FloveButton(
        stringResource(R.string.guess_yes),
        { actions.onJudge(RoundVerdict.Yes) },
        Modifier.fillMaxWidth(),
        size = FloveButtonSize.Large,
        loading = busy,
    )
    FloveButton(
        stringResource(R.string.guess_close),
        { actions.onJudge(RoundVerdict.Close) },
        Modifier.fillMaxWidth(),
        size = FloveButtonSize.Large,
        variant = FloveButtonVariant.Tonal,
        enabled = !busy,
    )
    FloveButton(
        stringResource(R.string.guess_no),
        { actions.onJudge(RoundVerdict.No) },
        variant = FloveButtonVariant.Ghost,
        enabled = !busy,
    )
}

/** The title is out: guessed, nearly, or not this time (mockups `hum-reveal`, `hum-right`). */
@Composable
internal fun ResultPage(
    state: GuessUi,
    round: GuessRound,
    actions: GuessActions,
) {
    val c = FloveTheme.colors
    val right = round.verdict == RoundVerdict.Yes
    val haptics = LocalHapticFeedback.current
    var burst by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(state.justGuessed) {
        if (state.justGuessed && burst == 0) {
            burst = 1
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    Box {
        SongGamePage(stringResource(R.string.hum_title), actions.onBack, glow = if (right) c.mint else c.rose) {
            if (right) GotIt(state, round, burst) else Revealed(state, round)
            Sound(state, round, actions.onListen)
            state.notice?.let { ProblemText(it.text()) }
            AfterRound(state, round, actions)
        }
        // they fly around the picture and stay away from the buttons
        if (right) FloatingHearts(Modifier.fillMaxWidth().height(FloveTheme.sizes.songScene * 2))
    }
}

@Composable
private fun ColumnScope.GotIt(
    state: GuessUi,
    round: GuessRound,
    burst: Int,
) {
    Box(contentAlignment = Alignment.Center) {
        SceneArt(Scene.Hum, size = FloveTheme.sizes.songScene)
        HeartBurst(burst, Modifier.matchParentSize())
    }
    GradientText(
        if (state.mine) {
            stringResource(R.string.guess_they_got_it, state.people.partner)
        } else {
            stringResource(R.string.guess_got_it)
        },
        Modifier.cardIn().semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
        },
        style = FloveTheme.type.hero.copy(textAlign = TextAlign.Center),
    )
    Named(null, round, small = true)
}

@Composable
private fun ColumnScope.Revealed(
    state: GuessUi,
    round: GuessRound,
) {
    val partner = state.people.partner
    val asked = round.stage(state.people.myId) == RoundStage.Asked
    Named(stringResource(if (state.mine) R.string.guess_you_hummed else R.string.guess_it_was), round)
    Guess(state, round)
    Centered(
        when {
            asked -> stringResource(R.string.guess_close_q)
            round.verdict == RoundVerdict.Close -> stringResource(R.string.guess_so_close)
            state.mine -> stringResource(R.string.guess_now_they_know, partner)
            else -> stringResource(R.string.guess_now_you_know)
        },
        FloveTheme.type.heading,
        FloveTheme.spacing.s3,
    )
    if (asked) Quiet(stringResource(R.string.guess_close_body, partner))
}

/** Hum one back, keep this one, or take my voice back. */
@Composable
private fun ColumnScope.AfterRound(
    state: GuessUi,
    round: GuessRound,
    actions: GuessActions,
) {
    // whoever listened hums next; the hummer waits for that
    if (!state.mine) {
        FloveButton(
            stringResource(R.string.guess_turn),
            actions.onSwap,
            Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s2),
            size = FloveButtonSize.Large,
            leadingIcon = FloveIcons.Mic,
        )
    }
    if (round.saved) {
        FlovePill(stringResource(R.string.guess_kept), tone = FlovePillTone.Mint, icon = FloveIcons.Check)
    } else {
        FloveButton(
            stringResource(R.string.guess_keep),
            actions.onKeep,
            Modifier.fillMaxWidth(),
            variant = FloveButtonVariant.Tonal,
            leadingIcon = FloveIcons.Heart,
            loading = state.busy == GuessBusy.Save,
        )
    }
    if (state.mine) TakeBack(R.string.guess_delete_voice, actions.onDelete)
}

@Composable
private fun TakeBack(
    text: Int,
    onDelete: () -> Unit,
) = FloveButton(
    stringResource(text),
    onDelete,
    Modifier.padding(top = FloveTheme.spacing.s2),
    variant = FloveButtonVariant.Ghost,
    size = FloveButtonSize.Small,
    leadingIcon = FloveIcons.Trash2,
)

/** The song's name in large, once I may know it. */
@Composable
private fun ColumnScope.Named(
    eyebrow: String?,
    round: GuessRound,
    small: Boolean = false,
) = Column(
    Modifier.cardIn(1).padding(top = FloveTheme.spacing.s2).semantics(mergeDescendants = true) {},
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    val c = FloveTheme.colors
    eyebrow?.let { Text(it.uppercase(), style = FloveTheme.type.eyebrow, color = c.roseText) }
    Centered(round.title.orEmpty(), if (small) FloveTheme.type.title else FloveTheme.type.hero)
    round.artist?.let { Quiet(it) }
}

/** The guess, with the hint or without. Whoever had no idea has no card. */
@Composable
private fun Guess(
    state: GuessUi,
    round: GuessRound,
) {
    val guess = round.guess ?: return
    val hint = round.hintUsed
    SaidCard(
        state.people,
        mine = !state.mine,
        label =
            if (state.mine) {
                stringResource(
                    if (hint) R.string.guess_theirs_hint else R.string.guess_theirs,
                    state.people.partner,
                )
            } else {
                stringResource(if (hint) R.string.guess_yours_hint else R.string.guess_yours)
            },
        text = guess,
        modifier = Modifier.padding(top = FloveTheme.spacing.s3).cardIn(2),
    )
}

/** The hum once more, for as long as there is a recording. */
@Composable
private fun Sound(
    state: GuessUi,
    round: GuessRound,
    onListen: () -> Unit,
) {
    val sound = round.sound
    if (sound == null) {
        VoiceGone()
        return
    }
    FloveCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
            val sounding = state.playback.of(round.id)
            HumLine(sound.peaks, sound.durationMs, sounding, onListen)
            if (sounding.failed) ProblemText(stringResource(R.string.guess_listen_failed))
        }
    }
}

@Composable
private fun Centered(
    text: String,
    style: TextStyle,
    above: Dp = FloveTheme.spacing.s1,
) = Text(
    text,
    Modifier.padding(top = above).semantics { heading() },
    style = style,
    color = FloveTheme.colors.text,
    textAlign = TextAlign.Center,
)

@Composable
private fun Quiet(text: String) =
    Text(text, style = FloveTheme.type.body, color = FloveTheme.colors.text2, textAlign = TextAlign.Center)
