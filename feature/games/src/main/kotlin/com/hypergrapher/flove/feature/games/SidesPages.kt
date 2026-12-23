package com.hypergrapher.flove.feature.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.hypergrapher.flove.core.common.flatMap
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.games.DotLine
import com.hypergrapher.flove.core.designsystem.games.GameOption
import com.hypergrapher.flove.core.designsystem.games.HintLine
import com.hypergrapher.flove.core.designsystem.games.LineSlider
import com.hypergrapher.flove.core.designsystem.games.MyFace
import com.hypergrapher.flove.core.designsystem.games.PartnerFace
import com.hypergrapher.flove.core.designsystem.games.PromptCard
import com.hypergrapher.flove.core.designsystem.games.PromptSide
import com.hypergrapher.flove.core.designsystem.games.QuoteCard
import com.hypergrapher.flove.core.designsystem.games.RankCompare
import com.hypergrapher.flove.core.designsystem.games.ResultHeading
import com.hypergrapher.flove.core.designsystem.games.RevealAnswers
import com.hypergrapher.flove.core.designsystem.games.SharedLine
import com.hypergrapher.flove.core.designsystem.games.SharedWish
import com.hypergrapher.flove.core.designsystem.games.TOP_PICKS
import com.hypergrapher.flove.core.designsystem.games.VerdictPill
import com.hypergrapher.flove.core.designsystem.games.color
import com.hypergrapher.flove.core.designsystem.games.icon
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.model.games.BucketItem
import com.hypergrapher.flove.core.model.games.BucketRules
import com.hypergrapher.flove.core.model.games.BucketWish
import com.hypergrapher.flove.core.model.games.CardVerdict
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.PromptBody
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.model.games.RoundRules
import com.hypergrapher.flove.core.model.withPartner
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.partner
import kotlin.collections.List
import kotlin.collections.mutableListOf

/** Two answers a step apart still count as the same place. */
private const val NEAR_LOW = 2.75f
private const val NEAR_HIGH = 3.25f

// --- Answering

/** Where I am between two ends. */
@Composable
internal fun LineInput(
    prompt: RoundPrompt,
    mine: GameValue?,
    actions: RoundActions,
) {
    val words = (1..LINE_STEPS).map { prompt.body.lineWords(it) }
    LineSlider(
        mine?.n,
        { actions.onAnswer(GameValue(n = it), false) },
        prompt.body.low.orEmpty(),
        prompt.body.high.orEmpty(),
        stringResource(R.string.round_line_hint),
        prompt.body.self,
        { words[it - 1] },
    )
}

@Composable
internal fun placeLabels(): (Int) -> String {
    val places = (1..TOP_PICKS).map { stringResource(R.string.round_rank_place, it) }
    return { places[it - 1] }
}

// --- Both answers

/** Same Page and the talk decks: the question, and under it where each of us stands. */
@Composable
internal fun SidesCard(
    prompt: RoundPrompt,
    type: GameType,
    state: RoundUiState,
    actions: RoundActions,
) {
    val partner = state.people.partner
    Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        PromptCard(
            type,
            PromptSide.Self,
            prompt.id,
            stringResource(R.string.round_who_us),
            prompt.question(partner),
        ) { PromptTag(prompt, type) }
        // on a slider the verdict waits for the dots to land (D-226)
        var landed by remember(prompt.id) { mutableStateOf(!prompt.showsDots()) }
        Sides(prompt, type, state) { landed = true }
        val verdict = RoundRules.verdict(type.key, prompt)
        val shown by animateFloatAsState(
            if (landed) 1f else 0f,
            tween(if (rememberAnimationsEnabled()) FloveMotion.MEDIUM else 0),
            label = "verdict",
        )
        VerdictPill(
            verdictText(verdict, prompt, partner),
            verdict.tone,
            Modifier
                .align(Alignment.CenterHorizontally)
                .graphicsLayer { alpha = shown }
                .then(if (landed) Modifier else Modifier.clearAndSetSemantics {}),
        )
        prompt.body.hint?.let { HintLine(it.withPartner(partner)) }
        Reactions(prompt, state, actions)
    }
}

private fun RoundPrompt.showsDots() =
    kind == RoundRules.KIND_SCALE && body.low != null && mine[RoundPrompt.ROLE_SELF]?.value != null &&
        theirs[RoundPrompt.ROLE_SELF]?.value != null

/** Our two answers in the shape the question asked for them. */
@Composable
internal fun ColumnScope.Sides(
    prompt: RoundPrompt,
    type: GameType,
    state: RoundUiState,
    onDotsLanded: () -> Unit = {},
) {
    val faces = state.people.faces
    val partner = state.people.partner
    val mine = prompt.mine[RoundPrompt.ROLE_SELF]
    val theirs = prompt.theirs[RoundPrompt.ROLE_SELF]
    val both = mine?.value != null && theirs?.value != null
    when {
        !both || prompt.kind == RoundRules.KIND_TEXT -> {
            Bubbles(prompt, state)
        }

        prompt.kind == RoundRules.KIND_SCALE && prompt.body.low != null -> {
            DotLine(sharedLine(prompt, partner), faces, onLanded = onDotsLanded)
        }

        prompt.kind == RoundRules.KIND_RANK -> {
            RankCompare(
                prompt.body.picked(mine.value),
                prompt.body.picked(theirs.value),
                stringResource(R.string.round_you),
                partner,
                faces,
            )
        }

        else -> {
            RevealAnswers(revealAnswers(type, prompt, partner), faces)
        }
    }
}

private fun PromptBody.picked(value: GameValue?): List<GameOption> =
    value?.top.orEmpty().mapNotNull { key -> options.firstOrNull { it.key == key }?.asOption() }

/** Named by its two ends: that is shorter than the question, and says what left and right mean. */
@Composable
private fun sharedLine(
    prompt: RoundPrompt,
    partner: String,
): SharedLine {
    val body = prompt.body
    val self = RoundPrompt.ROLE_SELF
    return SharedLine(
        label = "${body.low} · ${body.high}",
        mine = prompt.mine[self]?.value?.n,
        partner = prompt.theirs[self]?.value?.n,
        low = body.low.orEmpty(),
        high = body.high.orEmpty(),
        description =
            stringResource(
                R.string.round_line_cd,
                body.words(prompt.mine[self], true, partner),
                partner,
                body.words(prompt.theirs[self], false, partner),
            ),
    )
}

// --- Results

/** Every line of the round in one picture; null when the round had none. */
@Composable
internal fun roundLines(
    round: GameRound,
    partner: String,
): List<SharedLine> {
    val self = RoundPrompt.ROLE_SELF
    val lines = mutableListOf<SharedLine>()
    round.prompts
        .filter {
            it.kind == RoundRules.KIND_SCALE && it.body.low != null &&
                it.mine[self]?.value != null && it.theirs[self]?.value != null
        }.forEach { lines += sharedLine(it, partner) }
    return lines
}

/** What we agree on, in a few words; null when the card is not one we can sum up. */
@Composable
private fun alignedWords(prompt: RoundPrompt): String? {
    val self = RoundPrompt.ROLE_SELF
    val mine = prompt.mine[self]?.value
    val theirs = prompt.theirs[self]?.value
    val body = prompt.body
    val n = mine?.n
    val m = theirs?.n
    return when {
        n != null && m != null && body.low != null -> {
            val middle = (n + m) / 2f
            when {
                middle < NEAR_LOW -> body.low
                middle > NEAR_HIGH -> body.high
                else -> stringResource(R.string.round_line_between, body.low.orEmpty(), body.high.orEmpty())
            }
        }

        prompt.kind == RoundRules.KIND_RANK -> {
            RoundRules.sharedPicks(mine, theirs).mapNotNull { body.labelOf(it) }.joinToString(" · ")
        }

        else -> {
            body.labelOf(mine?.option)
        }
    }?.takeIf { it.isNotBlank() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SidesSections(
    round: GameRound,
    type: GameType,
    state: RoundUiState,
    actions: RoundActions,
    modifier: Modifier,
) {
    val partner = state.people.partner
    val aligned = round.prompts.filter { RoundRules.verdict(type.key, it) == CardVerdict.Aligned }
    if (aligned.isNotEmpty()) {
        Section(modifier) {
            ResultHeading(
                FloveIcons.Heart,
                stringResource(R.string.round_sec_aligned),
                FloveTheme.colors.rose,
                count = aligned.size,
            )
            aligned.forEachIndexed { i, prompt ->
                SharedWish(
                    alignedWords(prompt) ?: prompt.body.self,
                    prompt.body.icon(prompt.mine[RoundPrompt.ROLE_SELF]?.value) ?: FloveIcons.Heart,
                    state.people.faces,
                    FloveTheme.colors.rose,
                    index = i,
                    note = prompt.question(partner),
                )
            }
        }
    }
    if (type == GameType.SamePage) SharedPicks(round, state, actions, modifier)
    PauseWord(round, state, actions, modifier)
    RoundRules.gap(round)?.let { gap ->
        Section(modifier) {
            ResultHeading(
                FloveIcons.MessageCircleHeart,
                stringResource(R.string.round_sec_chat),
                FloveTheme.colors.amber,
            )
            QuoteCard(
                gap.question(partner),
                gap.body.hint
                    ?.withPartner(partner)
                    ?: stringResource(R.string.round_sec_chat_note),
                FloveTheme.colors.amber,
                icon = FloveIcons.MessageCircleHeart,
            ) {
                Sides(gap, type, state)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
                    verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
                ) {
                    FloveButton(
                        stringResource(R.string.round_discuss),
                        { actions.onThread(gap.id) },
                        variant = FloveButtonVariant.Soft,
                        leadingIcon = FloveIcons.MessageCircle,
                    )
                    FloveButton(
                        stringResource(R.string.round_call_button),
                        { actions.onPlanCall(gap.question(partner)) },
                        variant = FloveButtonVariant.Tonal,
                        leadingIcon = FloveIcons.CalendarPlus,
                    )
                }
            }
        }
    }
}

/** What is in both our top threes is something to do, so it can go on the bucket list. */
@Composable
private fun SharedPicks(
    round: GameRound,
    state: RoundUiState,
    actions: RoundActions,
    modifier: Modifier,
) {
    val self = RoundPrompt.ROLE_SELF
    val picks =
        round.prompts.filter { it.kind == RoundRules.KIND_RANK }.flatMap { prompt ->
            RoundRules
                .sharedPicks(prompt.mine[self]?.value, prompt.theirs[self]?.value)
                .mapNotNull { key -> prompt.body.options.firstOrNull { it.key == key } }
                .map { prompt to it }
        }
    if (picks.isEmpty()) return
    Section(modifier) {
        ResultHeading(
            FloveIcons.ListChecks,
            stringResource(R.string.round_sec_picks),
            FloveTheme.colors.mint,
            note = stringResource(R.string.round_sec_picks_note),
            count = picks.size,
        )
        picks.forEachIndexed { i, (prompt, option) ->
            SharedWish(
                option.label,
                optionIcon(option.icon),
                state.people.faces,
                FloveTheme.colors.mint,
                index = i,
                note = prompt.question(state.people.partner),
            ) {
                WantActions(
                    BucketWish(option.label, BucketItem.SAME_PAGE, BucketRules.pickKey(prompt.key, option.key)),
                    state,
                    actions,
                )
            }
        }
    }
}

/** The word that stops an argument for a while: both suggestions, and the one we keep. */
@Composable
private fun PauseWord(
    round: GameRound,
    state: RoundUiState,
    actions: RoundActions,
    modifier: Modifier,
) {
    val prompt = round.prompts.firstOrNull { it.special == RoundPrompt.SPECIAL_PAUSE_WORD } ?: return
    val self = RoundPrompt.ROLE_SELF
    val words =
        listOf(true to prompt.mine[self], false to prompt.theirs[self])
            .mapNotNull { (mine, answer) ->
                answer
                    ?.value
                    ?.text
                    ?.trim()
                    ?.let { mine to it }
            }
    // both faces only when both of us wrote this word; one word alone is whose it is (L14)
    val same = words.size == 2 && words[0].second.equals(words[1].second, ignoreCase = true)
    val offered = words.distinctBy { it.second.lowercase() }
    if (offered.isEmpty()) return
    val chosen = round.body.pauseWord
    Section(modifier) {
        ResultHeading(
            FloveIcons.Hand,
            stringResource(R.string.round_sec_pause),
            GameType.GrowTogether.color,
            note = stringResource(R.string.round_sec_pause_note),
        )
        offered.forEachIndexed { i, (mine, word) ->
            val ours = word.equals(chosen, ignoreCase = true)
            SharedWish(
                word,
                if (ours) FloveIcons.Check else FloveIcons.Hand,
                state.people.faces,
                GameType.GrowTogether.color,
                index = i,
                note = stringResource(R.string.round_pause_ours).takeIf { ours },
                face = if (same) null else pauseFace(mine, state),
                actions =
                    if (ours) {
                        null
                    } else {
                        {
                            FloveButton(
                                stringResource(R.string.round_pause_use),
                                { actions.onPauseWord(word) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                                variant = FloveButtonVariant.Soft,
                                size = FloveButtonSize.Small,
                            )
                        }
                    },
            )
        }
    }
}

/** Whose suggestion it was. */
private fun pauseFace(
    mine: Boolean,
    state: RoundUiState,
): @Composable () -> Unit =
    {
        if (mine) MyFace(state.people.faces, AvatarSize.Sm) else PartnerFace(state.people.faces, AvatarSize.Sm)
    }
