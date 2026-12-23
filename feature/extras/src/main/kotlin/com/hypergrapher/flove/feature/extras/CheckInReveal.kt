package com.hypergrapher.flove.feature.extras

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.games.CheckInQuestionCard
import com.hypergrapher.flove.core.designsystem.games.GameReaction
import com.hypergrapher.flove.core.designsystem.games.HeartsSideBySide
import com.hypergrapher.flove.core.designsystem.games.ParticleBurst
import com.hypergrapher.flove.core.designsystem.games.ParticleKind
import com.hypergrapher.flove.core.designsystem.games.ReactionBar
import com.hypergrapher.flove.core.designsystem.games.SmallPill
import com.hypergrapher.flove.core.designsystem.games.WordsSideBySide
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.model.games.CheckIn
import com.hypergrapher.flove.core.model.games.CheckInCard
import com.hypergrapher.flove.core.model.games.CheckInExperiment
import com.hypergrapher.flove.core.model.games.CheckInQuestion
import com.hypergrapher.flove.core.model.games.CheckInRules
import com.hypergrapher.flove.core.model.games.CheckInValue
import com.hypergrapher.flove.core.model.games.Experiment
import com.hypergrapher.flove.core.ui.games.GameFrame
import com.hypergrapher.flove.core.ui.games.ThreadActions
import com.hypergrapher.flove.core.ui.games.ThreadBody
import com.hypergrapher.flove.core.ui.games.dayText
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.games.promptAreaRes
import com.hypergrapher.flove.core.ui.games.reactionLabel
import com.hypergrapher.flove.core.ui.games.wishText
import com.hypergrapher.flove.core.ui.R as UiR

/** Both our answers, side by side, each with a reaction and "Tell me more". */
@Composable
internal fun RevealPage(
    checkIn: CheckIn,
    state: CheckInUiState,
    actions: CheckInActions,
) {
    LaunchedEffect(checkIn.id) { actions.onSeen() }
    val closeness = CheckInRules.closeness(checkIn)
    var burst by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { if (closeness == CheckInRules.Closeness.BothClose) burst = 1 }
    Box {
        GameFrame(
            stringResource(R.string.checkin_title),
            stringResource(R.string.checkin_week, dayText(checkIn.monday)),
            actions.onBack,
            footer = {
                FloveButton(
                    stringResource(R.string.checkin_done),
                    actions.onBack,
                    Modifier.fillMaxWidth(),
                    variant = FloveButtonVariant.Tonal,
                )
            },
        ) {
            val lead = checkIn.cards.firstOrNull { it.question.kind == CheckInQuestion.HEARTS }
            lead?.let { LeadCard(it, closeness, state, actions) }
            checkIn.cards
                .filter { it != lead && it.question.kind != CheckInQuestion.EXPERIMENT }
                .forEachIndexed { i, card -> BothCard(card, state, actions, Modifier.cardIn(i + 1)) }
            checkIn.experiment?.let {
                ExperimentOutcome(checkIn, it, state, actions, Modifier.cardIn(checkIn.cards.size))
            }
        }
        ParticleBurst(ParticleKind.Hearts, burst, Modifier.matchParentSize(), origin = OverTheHeadline)
    }
}

/** The hero of the reveal: how close we felt, on the week's own light. */
@Composable
private fun LeadCard(
    card: CheckInCard,
    closeness: CheckInRules.Closeness,
    state: CheckInUiState,
    actions: CheckInActions,
) {
    FloveCard(Modifier.cardIn(0).fillMaxWidth(), accent = FloveTheme.colors.mint, art = "checkin") {
        Column(
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            Text(
                stringResource(R.string.checkin_this_week).uppercase(),
                style = FloveTheme.type.eyebrow,
                color = FloveTheme.colors.mint,
            )
            Text(
                stringResource(
                    when (closeness) {
                        CheckInRules.Closeness.BothClose -> R.string.checkin_both_close
                        CheckInRules.Closeness.BothFar -> R.string.checkin_both_far
                        CheckInRules.Closeness.Open -> R.string.checkin_both_open
                    },
                ),
                Modifier.semantics { heading() },
                style = FloveTheme.type.gameTitle,
                color = FloveTheme.colors.text,
            )
            Hearts(card, state)
            Reactions(card, state, actions)
        }
    }
}

@Composable
private fun BothCard(
    card: CheckInCard,
    state: CheckInUiState,
    actions: CheckInActions,
    modifier: Modifier,
) {
    val q = card.question
    CheckInQuestionCard(promptAreaRes(q.area)?.let { stringResource(it) }.orEmpty(), q.reveal, modifier) {
        if (q.kind == CheckInQuestion.HEARTS) {
            Hearts(card, state)
        } else {
            WordsSideBySide(
                card.mine?.text,
                card.theirs?.text,
                stringResource(R.string.extras_you),
                state.people.partner,
                stringResource(R.string.checkin_no_words),
            )
        }
        Reactions(card, state, actions, Modifier.padding(top = FloveTheme.spacing.s3))
    }
}

@Composable
private fun Hearts(
    card: CheckInCard,
    state: CheckInUiState,
) {
    val res = LocalResources.current
    HeartsSideBySide(
        card.mine?.n,
        card.theirs?.n,
        stringResource(R.string.extras_you),
        state.people.partner,
        state.people.faces,
    ) { name, value -> "$name: " + res.getString(R.string.extras_cd_hearts, value ?: 0, HEARTS) }
}

@Composable
private fun Reactions(
    card: CheckInCard,
    state: CheckInUiState,
    actions: CheckInActions,
    modifier: Modifier = Modifier,
) = ReactionBar(
    GameReaction.fromKey(card.myReaction),
    GameReaction.fromKey(card.partnerReaction),
    { actions.onReact(card, it) },
    { reactionLabel(it) },
    if (card.messages > 0) {
        pluralStringResource(UiR.plurals.game_tell_more_count, card.messages, card.messages)
    } else {
        stringResource(UiR.string.game_tell_more)
    },
    { actions.onThread(card.id) },
    state.people.faces,
    modifier,
)

/** What we both said about the experiment, and one more week of it. */
@Composable
private fun ExperimentOutcome(
    checkIn: CheckIn,
    experiment: CheckInExperiment,
    state: CheckInUiState,
    actions: CheckInActions,
    modifier: Modifier,
) {
    val card = checkIn.cards.firstOrNull { it.question.kind == CheckInQuestion.EXPERIMENT } ?: return
    val said = listOf(card.mine?.tried, card.theirs?.tried)
    val title =
        when {
            said.all { it == CheckInValue.YES } -> R.string.checkin_exp_both
            CheckInValue.YES in said -> R.string.checkin_exp_one
            CheckInValue.CHANGE in said -> R.string.checkin_exp_change
            else -> R.string.checkin_exp_not_yet
        }
    // "One more week" makes it active again
    val again = experiment.status == Experiment.STATUS_ACTIVE
    CheckInQuestionCard(
        stringResource(R.string.checkin_experiment),
        stringResource(title),
        modifier,
        color = FloveTheme.colors.violet2,
        icon = FloveIcons.FlaskConical,
    ) {
        Text(wishText(experiment.title), style = FloveTheme.type.body, color = FloveTheme.colors.text2)
        FlowRow(
            Modifier.padding(top = FloveTheme.spacing.s2),
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (again) {
                SmallPill(
                    stringResource(R.string.checkin_exp_until, dayText(experiment.endsOn)),
                    icon = FloveIcons.Check,
                )
            } else {
                FloveButton(
                    stringResource(R.string.checkin_exp_more),
                    actions.onOneMoreWeek,
                    Modifier.minimumInteractiveComponentSize(),
                    variant = FloveButtonVariant.Soft,
                    size = FloveButtonSize.Small,
                    leadingIcon = FloveIcons.RotateCw,
                    enabled = !state.busy,
                )
            }
            FloveButton(
                stringResource(
                    if (CheckInValue.CHANGE in said) R.string.checkin_exp_choose else R.string.checkin_exp_learned,
                ),
                actions.onLearned,
                Modifier.minimumInteractiveComponentSize(),
                variant = FloveButtonVariant.Ghost,
                size = FloveButtonSize.Small,
            )
        }
    }
}

@Composable
internal fun ColumnScope.CheckInThreadSheet(
    thread: CheckInThread,
    card: CheckInCard,
    state: CheckInUiState,
    actions: ThreadActions,
) {
    val partner = state.people.partner
    val res = LocalResources.current
    Text(
        stringResource(UiR.string.game_tell_more).uppercase(),
        Modifier.fillMaxWidth(),
        style = FloveTheme.type.eyebrow,
        color = FloveTheme.colors.mint,
    )
    Text(
        card.question.reveal,
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s1).semantics { heading() },
        style = FloveTheme.type.cardTitle,
        color = FloveTheme.colors.text,
    )
    listOf(stringResource(R.string.extras_you) to card.mine, partner to card.theirs).forEach { (name, value) ->
        val said =
            value?.text ?: value?.n?.let { res.getString(R.string.extras_cd_hearts, it, HEARTS) } ?: return@forEach
        Text(
            "$name: $said",
            Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s1),
            style = FloveTheme.type.small,
            color = FloveTheme.colors.text2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    ThreadBody(thread.ui, partner, state.people.myId, actions)
}

private const val HEARTS = 5

/** Where the hearts fly from, as parts of the screen. */
@Suppress("MagicNumber")
private val OverTheHeadline = Offset(0.5f, 0.25f)
