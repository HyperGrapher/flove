package com.hypergrapher.flove.feature.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextArea
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.games.AreaTag
import com.hypergrapher.flove.core.designsystem.games.ChoiceTiles
import com.hypergrapher.flove.core.designsystem.games.GameOption
import com.hypergrapher.flove.core.designsystem.games.PartnerPill
import com.hypergrapher.flove.core.designsystem.games.PromptCard
import com.hypergrapher.flove.core.designsystem.games.PromptSide
import com.hypergrapher.flove.core.designsystem.games.RankTopThree
import com.hypergrapher.flove.core.designsystem.games.RungLadder
import com.hypergrapher.flove.core.designsystem.games.ScaleHearts
import com.hypergrapher.flove.core.designsystem.games.SegmentProgress
import com.hypergrapher.flove.core.designsystem.games.TOP_PICKS
import com.hypergrapher.flove.core.designsystem.games.TimerRing
import com.hypergrapher.flove.core.designsystem.games.TwoWayPick
import com.hypergrapher.flove.core.designsystem.games.WhoPicker
import com.hypergrapher.flove.core.designsystem.games.color
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.model.games.RoundRules
import com.hypergrapher.flove.core.ui.games.depthRes
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.nameRes
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.games.promptAreaRes
import com.hypergrapher.flove.core.ui.games.rungRes

private const val PICK_MILLIS = 5_000f
private const val MAX_TEXT = 500

/** A pause word is short enough to say in the middle of an argument. */
private const val MAX_WORD = 30

/** One tap answers and goes on. */
private val OneTap = setOf(GameType.ThisOrThat, GameType.MostLikely, GameType.WishList)

/** One card at a time: the question, my answer, and Pass (docs/design/13-explore-games.md §7.2). */
@Composable
internal fun PlayPage(
    page: RoundPage.Play,
    round: GameRound,
    type: GameType,
    state: RoundUiState,
    actions: RoundActions,
) {
    val prompt = round.prompts.getOrNull(page.index) ?: return
    val guess = page.role == RoundPrompt.ROLE_GUESS
    RoundFrame(
        round.card.title,
        stringResource(R.string.round_sub_play, stringResource(type.nameRes), page.index + 1, round.prompts.size),
        actions,
        footer = { PlayFooter(page, prompt, type, state, actions) },
    ) {
        SegmentProgress(
            page.index,
            round.prompts.size,
            type.color,
            stringResource(R.string.round_cd_progress, page.index + 1, round.prompts.size),
        )
        PartnerLine(round, state)
        if (type == GameType.DeepTalk) Rungs(round, prompt)
        // This or That is only the two tiles, and a wish is the card itself: they are the question
        if (type != GameType.ThisOrThat && type != GameType.WishList) {
            PromptCard(
                type,
                if (guess) PromptSide.Guess else PromptSide.Self,
                prompt.id,
                whoLine(type, prompt, guess, state.people.partner),
                prompt.question(state.people.partner, page.role),
                faces = state.people.faces.takeIf { type == GameType.KnowMe },
                hint =
                    stringResource(R.string.round_partner_wrote, state.people.partner)
                        .takeIf { type == GameType.DeepTalk && prompt.partnerDone },
            ) { PromptTag(prompt, type) }
        }
        AnswerInput(page, prompt, type, state, actions)
        if (page.index == 0 && !guess) {
            FloveButton(
                stringResource(R.string.round_how_link),
                { actions.onSheet(RoundSheet.HowItWorks) },
                Modifier.align(Alignment.CenterHorizontally),
                variant = FloveButtonVariant.Ghost,
                size = FloveButtonSize.Small,
                leadingIcon = FloveIcons.MessageCircleQuestion,
            )
        }
    }
}

@Composable
private fun whoLine(
    type: GameType,
    prompt: RoundPrompt,
    guess: Boolean,
    partner: String,
): String =
    when {
        guess -> stringResource(R.string.round_who_guess, partner)
        type == GameType.MostLikely -> stringResource(R.string.round_who_likely)
        type == GameType.DeepTalk -> stringResource(rungRes(prompt.depth))
        type == GameType.SamePage || type == GameType.GrowTogether -> stringResource(R.string.round_who_us)
        else -> stringResource(R.string.round_who_self)
    }

@Composable
internal fun PromptTag(
    prompt: RoundPrompt,
    type: GameType,
) {
    val area = promptAreaRes(prompt.area)?.let { stringResource(it) } ?: return
    AreaTag(
        area,
        prompt.depth,
        type.color,
        stringResource(R.string.round_area_cd, area, stringResource(depthRes(prompt.depth))),
    )
}

/** Where the partner is, never what they said. */
@Composable
internal fun PartnerLine(
    round: GameRound,
    state: RoundUiState,
) {
    val card = round.card
    val partner = state.people.partner
    val deep = card.typeKey == GameType.DeepTalk.key
    val (strong, rest) =
        when {
            state.partnerInRound -> {
                stringResource(R.string.round_pill_here, partner) to
                    stringResource(R.string.round_pill_here_on, card.partnerDone, card.size)
            }

            card.live -> {
                stringResource(R.string.round_pill_away, partner) to stringResource(R.string.round_pill_away_text)
            }

            card.partnerDone == 0 -> {
                stringResource(R.string.round_pill_not_started, partner) to ""
            }

            deep -> {
                stringResource(R.string.round_pill_on, partner, card.partnerDone, card.size) to
                    stringResource(R.string.round_pill_open_each)
            }

            card.partnerFinishedAt != null -> {
                stringResource(R.string.round_pill_finished, partner, card.size) to
                    stringResource(if (card.sharedOnly) R.string.round_pill_shared else R.string.round_pill_sealed)
            }

            else -> {
                stringResource(R.string.round_pill_on, partner, card.partnerDone, card.size) to ""
            }
        }
    PartnerPill(
        buildAnnotatedString {
            withStyle(SpanStyle(FloveTheme.colors.text, fontWeight = FloveTheme.type.label.fontWeight)) {
                append(strong)
            }
            append(rest)
        },
        state.people.faces,
        live = state.partnerInRound,
        locked = card.partnerDone > 0,
    )
}

@Composable
private fun Rungs(
    round: GameRound,
    prompt: RoundPrompt,
) {
    val depths =
        round.prompts
            .map { it.depth }
            .distinct()
            .sorted()
    if (depths.size > 1) RungLadder(depths.map { stringResource(rungRes(it)) }, depths.indexOf(prompt.depth))
}

@Composable
private fun AnswerInput(
    page: RoundPage.Play,
    prompt: RoundPrompt,
    type: GameType,
    state: RoundUiState,
    actions: RoundActions,
) {
    val mine = prompt.mine[page.role]?.value
    val enter = prompt.id + page.role
    val color = if (page.role == RoundPrompt.ROLE_GUESS) FloveTheme.colors.rose else type.color
    when {
        prompt.kind == RoundRules.KIND_TEXT -> {
            FloveTextArea(
                state.drafts[prompt.id] ?: mine?.text.orEmpty(),
                { actions.onDraft(prompt.id, it) },
                stringResource(R.string.round_write),
                Modifier.fillMaxWidth(),
                placeholder = stringResource(R.string.round_write_hint),
                maxLength = if (prompt.special == RoundPrompt.SPECIAL_PAUSE_WORD) MAX_WORD else MAX_TEXT,
            )
        }

        prompt.kind == RoundRules.KIND_SCALE && prompt.body.low != null -> {
            LineInput(prompt, mine, actions)
        }

        prompt.kind == RoundRules.KIND_RANK -> {
            RankTopThree(
                prompt.body.options.map { it.asOption() },
                state.picks(prompt),
                { actions.onRank(prompt.id, it) },
                color,
                numberLabel = placeLabels(),
                enterKey = enter,
            )
            InputHint(stringResource(R.string.round_rank_hint))
        }

        prompt.kind == RoundRules.KIND_CONSENT -> {
            WishInput(prompt, mine, state, actions)
        }

        prompt.kind == RoundRules.KIND_SCALE -> {
            ScaleHearts(
                mine?.n,
                { actions.onAnswer(GameValue(n = it), false) },
                stringResource(R.string.round_scale_low),
                stringResource(R.string.round_scale_high),
                description = scaleDescriptions(),
            )
        }

        prompt.kind == RoundRules.KIND_WHO -> {
            WhoPicker(
                state.people.faces,
                stringResource(R.string.round_me),
                state.people.partner,
                stringResource(R.string.round_both),
                mine?.who,
                { actions.onAnswer(GameValue(who = it), true) },
                color,
                enterKey = enter,
            )
            InputHint(stringResource(R.string.round_likely_hint))
        }

        type == GameType.ThisOrThat && prompt.body.options.size == 2 -> {
            TwoWay(prompt, mine, enter, state, actions)
        }

        else -> {
            ChoiceTiles(
                prompt.body.options.map { it.asOption() },
                mine?.option,
                { actions.onAnswer(GameValue(option = it), false) },
                color,
                enterKey = enter,
            )
        }
    }
}

internal fun com.hypergrapher.flove.core.model.games.PromptOption.asOption() = GameOption(key, label, optionIcon(icon))

@Composable
private fun scaleDescriptions(): (Int) -> String {
    val all = (1..HEARTS).map { stringResource(R.string.round_scale_cd, it) }
    return { all[it - 1] }
}

@Composable
internal fun InputHint(text: String) =
    Text(
        text,
        Modifier.fillMaxWidth(),
        style = FloveTheme.type.caption,
        color = FloveTheme.colors.text2,
        textAlign = TextAlign.Center,
    )

/** Two tiles, one tap. While we are both here a five-second ring runs; a card without a pick is passed. */
@Composable
private fun TwoWay(
    prompt: RoundPrompt,
    mine: GameValue?,
    enter: Any,
    state: RoundUiState,
    actions: RoundActions,
) {
    val timed = state.round?.card?.live == true && state.partnerInRound && mine == null
    val left = remember(prompt.id) { mutableFloatStateOf(1f) }
    val onPass by rememberUpdatedState(actions.onPass)
    LaunchedEffect(prompt.id, timed) {
        if (!timed) return@LaunchedEffect
        // counted in frames, not as an animation: "remove animations" must not end the time at once
        val start = withFrameMillis { it } - ((1f - left.floatValue) * PICK_MILLIS).toLong()
        while (left.floatValue > 0f) {
            withFrameMillis { left.floatValue = 1f - (it - start) / PICK_MILLIS }
        }
        onPass()
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            prompt.body.self.ifBlank { stringResource(R.string.round_who_pick) },
            Modifier.weight(1f),
            style = FloveTheme.type.label,
            color = FloveTheme.colors.text2,
        )
        PromptTag(prompt, GameType.ThisOrThat)
    }
    val timerText = stringResource(R.string.round_cd_timer)
    TwoWayPick(
        prompt.body.options[0].asOption(),
        prompt.body.options[1].asOption(),
        mine?.option,
        { actions.onAnswer(GameValue(option = it), true) },
        stringResource(R.string.round_or),
        enterKey = enter,
        timer =
            if (timed) {
                {
                    TimerRing(
                        { left.floatValue },
                        GameType.ThisOrThat.color,
                        Modifier.semantics { contentDescription = timerText },
                    )
                }
            } else {
                null
            },
    )
    InputHint(stringResource(R.string.round_fast))
}

@Composable
private fun PlayFooter(
    page: RoundPage.Play,
    prompt: RoundPrompt,
    type: GameType,
    state: RoundUiState,
    actions: RoundActions,
) {
    val opened = state.round?.prompts?.count { it.open } ?: 0
    if (opened > 0) {
        FloveButton(
            pluralStringResource(R.plurals.round_opened, opened, opened),
            { actions.onSheet(RoundSheet.Opened) },
            Modifier.fillMaxWidth(),
            variant = FloveButtonVariant.Soft,
            size = FloveButtonSize.Small,
            leadingIcon = FloveIcons.MailOpen,
        )
    }
    val mine = prompt.mine[page.role]
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        if (page.index > 0 || page.role == RoundPrompt.ROLE_GUESS) {
            FloveIconButton(FloveIcons.ArrowLeft, stringResource(R.string.round_cd_back), actions.onBack, filled = true)
        }
        val oneTap = type in OneTap
        // an answered one-tap card (after going back) needs a way on without a new tap
        val showNext = !oneTap || mine != null
        // on a wish the three choices are the answer; there is nothing else to pass to (L5)
        if (prompt.kind != RoundRules.KIND_CONSENT) {
            FloveButton(
                stringResource(R.string.round_pass),
                actions.onPass,
                if (showNext) Modifier else Modifier.weight(1f),
                variant = FloveButtonVariant.Ghost,
            )
        }
        if (showNext) {
            NextButton(page, prompt, type, state, actions, Modifier.weight(1f))
        }
    }
}

@Composable
private fun NextButton(
    page: RoundPage.Play,
    prompt: RoundPrompt,
    type: GameType,
    state: RoundUiState,
    actions: RoundActions,
    modifier: Modifier,
) {
    val mine = prompt.mine[page.role]
    val draft = state.drafts[prompt.id] ?: mine?.value?.text.orEmpty()
    val writing = prompt.kind == RoundRules.KIND_TEXT
    val text =
        when {
            type == GameType.DeepTalk && prompt.partnerDone -> {
                stringResource(R.string.round_share_open)
            }

            type == GameType.DeepTalk -> {
                stringResource(R.string.round_share)
            }

            type == GameType.KnowMe && page.role == RoundPrompt.ROLE_SELF -> {
                stringResource(R.string.round_to_guess, state.people.partner)
            }

            else -> {
                stringResource(R.string.round_next)
            }
        }
    FloveButton(
        text,
        {
            when {
                // an open card takes no other text any more; what I typed stays in the field until I go on
                !writing || prompt.open || draft.trim() == mine?.value?.text -> actions.onNext()

                else -> actions.onShare(prompt.id)
            }
        },
        modifier,
        enabled =
            when {
                writing -> draft.isNotBlank()
                prompt.kind == RoundRules.KIND_RANK -> state.picks(prompt).size == TOP_PICKS
                else -> mine != null
            },
    )
}

private const val HEARTS = 5
