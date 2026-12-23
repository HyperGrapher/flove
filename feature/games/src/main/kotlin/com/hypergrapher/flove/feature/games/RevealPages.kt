package com.hypergrapher.flove.feature.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.common.getOrNull
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.games.AnswerBubble
import com.hypergrapher.flove.core.designsystem.games.ExchangeCard
import com.hypergrapher.flove.core.designsystem.games.FlipCard
import com.hypergrapher.flove.core.designsystem.games.GameReaction
import com.hypergrapher.flove.core.designsystem.games.HintLine
import com.hypergrapher.flove.core.designsystem.games.ParticleBurst
import com.hypergrapher.flove.core.designsystem.games.ParticleKind
import com.hypergrapher.flove.core.designsystem.games.PromptCard
import com.hypergrapher.flove.core.designsystem.games.PromptSide
import com.hypergrapher.flove.core.designsystem.games.ReactionBar
import com.hypergrapher.flove.core.designsystem.games.RevealBack
import com.hypergrapher.flove.core.designsystem.games.RevealDots
import com.hypergrapher.flove.core.designsystem.games.RevealFront
import com.hypergrapher.flove.core.designsystem.games.VerdictPill
import com.hypergrapher.flove.core.designsystem.games.color
import com.hypergrapher.flove.core.model.games.CardVerdict
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.model.games.RoundPrompt.Companion.ROLE_SELF
import com.hypergrapher.flove.core.model.games.RoundRules
import com.hypergrapher.flove.core.model.withPartner
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.games.promptAreaRes
import com.hypergrapher.flove.core.ui.games.reactionLabel
import com.hypergrapher.flove.core.ui.games.rungRes
import com.hypergrapher.flove.core.ui.R as UiR

/** The burst waits until the card faces us. */
private const val BURST_DELAY = 520L

/** Hearts wait until both dots are on the line. */
private const val DOTS_LANDED = 1_200L

/** The finished round, card by card: tap to flip, read, react, go on (docs/design/13-explore-games.md §7.4). */
@Composable
internal fun RevealPage(
    page: RoundPage.Reveal,
    round: GameRound,
    type: GameType,
    state: RoundUiState,
    actions: RoundActions,
) {
    val prompt = round.prompts.getOrNull(page.index) ?: return
    val last = page.index == round.prompts.lastIndex
    // these games have nothing to guess, so their cards lie open
    val flipped = page.flipped || type.liesOpen
    RoundFrame(
        round.card.title,
        stringResource(R.string.round_sub_reveal, page.index + 1, round.prompts.size),
        actions,
        footer = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!last) {
                    FloveButton(
                        stringResource(R.string.round_skip),
                        actions.onSkip,
                        variant = FloveButtonVariant.Ghost,
                    )
                }
                FloveButton(
                    when {
                        !flipped -> stringResource(R.string.round_tap_flip)
                        last -> stringResource(R.string.round_see_results)
                        else -> stringResource(R.string.round_next_card)
                    },
                    { if (flipped) actions.onNextCard() else actions.onFlip(prompt.id) },
                    Modifier.weight(1f),
                )
            }
        },
        centered = true,
        top = {
            RevealDots(
                page.index,
                round.prompts.mapIndexed { i, p ->
                    if (i < page.index || p.id in state.seen) RoundRules.verdict(type.key, p).match else null
                },
                type.color,
                stringResource(R.string.round_cd_progress, page.index + 1, round.prompts.size),
            )
        },
    ) {
        TurningCard(prompt, flipped, type, state, actions, { actions.onFlip(prompt.id) }, null)
    }
}

/** A card that opens on its own. Live it waits here for the partner and turns over on both phones at once. */
@Composable
internal fun CardPage(
    page: RoundPage.Card,
    round: GameRound,
    type: GameType,
    state: RoundUiState,
    actions: RoundActions,
) {
    val prompt = round.prompts.getOrNull(page.index) ?: return
    val partner = state.people.partner
    val waiting = !prompt.open
    RoundFrame(
        round.card.title,
        stringResource(R.string.round_sub_reveal, page.index + 1, round.prompts.size),
        actions,
        footer = {
            FloveButton(
                stringResource(
                    when {
                        waiting -> R.string.round_live_go_on
                        page.index == round.prompts.lastIndex -> R.string.round_see_results
                        else -> R.string.round_next_card
                    },
                ),
                actions.onNextCard,
                Modifier.fillMaxWidth(),
                variant = if (waiting) FloveButtonVariant.Tonal else FloveButtonVariant.Primary,
            )
        },
        centered = true,
        top = {
            RevealDots(
                page.index,
                round.prompts.map {
                    if (it.open &&
                        it.id in state.seen
                    ) {
                        RoundRules.verdict(type.key, it).match
                    } else {
                        null
                    }
                },
                type.color,
                stringResource(R.string.round_cd_progress, page.index + 1, round.prompts.size),
            )
        },
    ) {
        val waitText =
            stringResource(
                if (state.partnerInRound) R.string.round_live_choosing else R.string.round_live_away,
                partner,
            )
        TurningCard(prompt, page.flipped, type, state, actions, null, waitText)
    }
}

/** Shown with both answers at once: there is no closed side to turn. */
private val GameType.liesOpen get() = this in setOf(GameType.DeepTalk, GameType.SamePage, GameType.GrowTogether)

/** The card itself with its burst: hearts for a match, stars for something new, confetti when both said ME. */
@Composable
private fun TurningCard(
    prompt: RoundPrompt,
    flipped: Boolean,
    type: GameType,
    state: RoundUiState,
    actions: RoundActions,
    onFlip: (() -> Unit)?,
    waitText: String?,
) = key(prompt.id) {
    val verdict = RoundRules.verdict(type.key, prompt)
    var burst by remember { mutableIntStateOf(0) }
    // a card that is open when it comes into view (after a rotation) does not burst again
    val before = remember { flipped && !type.liesOpen }
    LaunchedEffect(flipped) { if (flipped && !before) burst = 1 }
    Box {
        if (type == GameType.DeepTalk && flipped) {
            Exchange(prompt, state, actions)
        } else if (type.liesOpen) {
            SidesCard(prompt, type, state, actions)
        } else {
            FlipCard(
                flipped,
                front = {
                    RevealFront(
                        prompt.revealQuestion(type, state.people.partner),
                        waitText ?: stringResource(R.string.round_tap_flip),
                        state.people.faces,
                        type.color,
                        onFlip,
                    )
                },
                back = { CardBack(prompt, verdict, type, state, actions) },
            )
        }
        burstOf(verdict)?.let {
            ParticleBurst(
                it,
                burst,
                Modifier.matchParentSize(),
                startDelayMillis =
                    when (type) {
                        GameType.DeepTalk -> 0
                        GameType.SamePage, GameType.GrowTogether -> DOTS_LANDED
                        else -> BURST_DELAY
                    },
            )
        }
    }
}

private fun burstOf(verdict: CardVerdict): ParticleKind? =
    when (verdict) {
        CardVerdict.BothSaidMe -> ParticleKind.Confetti
        CardVerdict.NowYouKnow, CardVerdict.TinyDebate, CardVerdict.Differ -> ParticleKind.Stars
        CardVerdict.Passed, CardVerdict.WorthAChat -> null
        else -> ParticleKind.Hearts
    }

/** "Morning person or night owl": a pair is named by its two sides when it has no question of its own. */
@Composable
internal fun RoundPrompt.revealQuestion(
    type: GameType,
    partner: String,
): String {
    val own = question(partner)
    return when {
        type == GameType.MostLikely -> stringResource(R.string.round_who_likely) + "\n" + own
        own.isBlank() -> body.options.joinToString(" ${stringResource(R.string.round_or)} ") { it.label }
        else -> own
    }
}

/** The question on one line of a list, where the game's name already says "who's more likely to". */
@Composable
internal fun RoundPrompt.listQuestion(
    type: GameType,
    partner: String,
): String = if (type == GameType.MostLikely) question(partner) else revealQuestion(type, partner)

@Composable
internal fun CardBack(
    prompt: RoundPrompt,
    verdict: CardVerdict,
    type: GameType,
    state: RoundUiState,
    actions: RoundActions,
) {
    val partner = state.people.partner
    RevealBack(
        prompt.revealQuestion(type, partner),
        { VerdictPill(verdictText(verdict, prompt, partner), verdict.tone) },
        revealAnswers(type, prompt, partner),
        state.people.faces,
        hint = prompt.body.hint?.withPartner(partner),
    ) { Reactions(prompt, state, actions) }
}

@Composable
internal fun Reactions(
    prompt: RoundPrompt,
    state: RoundUiState,
    actions: RoundActions,
) {
    ReactionBar(
        GameReaction.fromKey(prompt.myReaction),
        GameReaction.fromKey(prompt.partnerReaction),
        { actions.onReact(prompt.id, it.key) },
        { reactionLabel(it) },
        if (prompt.messages > 0) {
            pluralStringResource(UiR.plurals.game_tell_more_count, prompt.messages, prompt.messages)
        } else {
            stringResource(UiR.string.game_tell_more)
        },
        { actions.onThread(prompt.id) },
        state.people.faces,
        partnerPicked = stringResource(R.string.round_r_partner, state.people.partner),
    )
}

/** What we both wrote on a Deep Talk card, with reactions. */
@Composable
private fun Exchange(
    prompt: RoundPrompt,
    state: RoundUiState,
    actions: RoundActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        PromptCard(
            GameType.DeepTalk,
            PromptSide.Self,
            prompt.id,
            stringResource(rungRes(prompt.depth)),
            prompt.question(state.people.partner),
        ) { PromptTag(prompt, GameType.DeepTalk) }
        Bubbles(prompt, state)
        prompt.body.hint?.let { HintLine(it.withPartner(state.people.partner)) }
        Reactions(prompt, state, actions)
    }
}

@Composable
internal fun ColumnScope.Bubbles(
    prompt: RoundPrompt,
    state: RoundUiState,
) {
    val partner = state.people.partner
    val self = RoundPrompt.ROLE_SELF
    AnswerBubble(
        prompt.body.words(prompt.mine[self], true, partner),
        stringResource(R.string.round_you),
        mine = true,
        index = 1,
    )
    AnswerBubble(prompt.body.words(prompt.theirs[self], false, partner), partner, mine = false, index = 3)
}

/** An open card in a list: Deep Talk as an exchange, the others as their open side. */
@Composable
internal fun OpenCard(
    prompt: RoundPrompt,
    type: GameType,
    state: RoundUiState,
    actions: RoundActions,
    own: (@Composable ColumnScope.() -> Unit)? = null,
) {
    if (type.liesOpen && type != GameType.DeepTalk) {
        SidesCard(prompt, type, state, actions)
        return
    }
    if (type != GameType.DeepTalk) {
        CardBack(prompt, RoundRules.verdict(type.key, prompt), type, state, actions)
        return
    }
    ExchangeCard(
        stringResource(rungRes(prompt.depth)),
        promptAreaRes(prompt.area)?.let { stringResource(it) }.orEmpty(),
        prompt.question(state.people.partner),
        prompt.depth,
    ) {
        Bubbles(prompt, state)
        Reactions(prompt, state, actions)
        own?.invoke(this)
    }
}
