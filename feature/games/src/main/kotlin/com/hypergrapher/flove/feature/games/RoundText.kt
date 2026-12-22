package com.hypergrapher.flove.feature.games

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.games.Consent
import com.hypergrapher.flove.core.designsystem.games.GameReaction
import com.hypergrapher.flove.core.designsystem.games.RevealAnswer
import com.hypergrapher.flove.core.designsystem.games.VerdictTone
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.model.games.CardVerdict
import com.hypergrapher.flove.core.model.games.GameAnswer
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.GuessResult
import com.hypergrapher.flove.core.model.games.PromptBody
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.model.games.RoundRules
import com.hypergrapher.flove.core.model.withPartner

private const val SELF = RoundPrompt.ROLE_SELF
private const val GUESS = RoundPrompt.ROLE_GUESS

/** The question as it is asked in [role]: about me, or about the partner. */
internal fun RoundPrompt.question(
    partner: String,
    role: String = SELF,
): String = (body.guess.takeIf { role == GUESS } ?: body.self).withPartner(partner)

/** An answer in words. [mine]: whose view a "who" answer is from. */
@Composable
@ReadOnlyComposable
internal fun PromptBody.words(
    answer: GameAnswer?,
    mine: Boolean,
    partner: String,
): String =
    when {
        answer == null -> stringResource(R.string.round_no_answer)
        answer.deleted -> stringResource(R.string.round_deleted)
        answer.passed -> stringResource(R.string.round_v_passed)
        else -> words(answer.value ?: GameValue(), mine, partner)
    }

@Composable
@ReadOnlyComposable
internal fun PromptBody.words(
    value: GameValue,
    mine: Boolean,
    partner: String,
): String {
    val hearts = value.n
    return when {
        value.option != null -> {
            labelOf(value.option).orEmpty()
        }

        value.top != null -> {
            value.top
                .orEmpty()
                .mapNotNull(::labelOf)
                .joinToString(", ")
        }

        value.consent != null -> {
            stringResource(Consent.fromKey(value.consent)?.labelRes ?: R.string.round_no_answer)
        }

        hearts != null && low != null -> {
            lineWords(hearts)
        }

        hearts != null -> {
            stringResource(R.string.round_scale_value, hearts)
        }

        value.who == "both" -> {
            stringResource(R.string.round_both)
        }

        value.who != null -> {
            if ((value.who == "me") == mine) stringResource(R.string.round_you) else partner
        }

        else -> {
            value.text.orEmpty()
        }
    }
}

internal val Consent.labelRes: Int
    get() =
        when (this) {
            Consent.No -> R.string.round_wish_no
            Consent.Maybe -> R.string.round_wish_maybe
            Consent.Yes -> R.string.round_wish_yes
        }

/** A place on the line in words: at an end, closer to it, or in the middle. */
@Composable
@ReadOnlyComposable
internal fun PromptBody.lineWords(step: Int): String {
    val middle = (LINE_STEPS + 1) / 2
    val end = if (step < middle) low.orEmpty() else high.orEmpty()
    return when (step) {
        middle -> stringResource(R.string.round_line_middle)
        1, LINE_STEPS -> end
        else -> stringResource(R.string.round_line_more, end)
    }
}

internal const val LINE_STEPS = 5

internal fun PromptBody.icon(value: GameValue?): ImageVector? =
    options.firstOrNull { it.key == value?.option }?.let { optionIcon(it.icon) }

/** The answers on the open side of a card, in the order they are read. */
@Composable
@ReadOnlyComposable
internal fun revealAnswers(
    type: GameType,
    prompt: RoundPrompt,
    partner: String,
): List<RevealAnswer> {
    val mine = prompt.mine
    val theirs = prompt.theirs

    @Composable
    @ReadOnlyComposable
    fun answer(
        label: String,
        value: GameAnswer?,
        byMe: Boolean,
        hit: Boolean,
    ) = RevealAnswer(label, prompt.body.words(value, byMe, partner), byMe, hit, prompt.body.icon(value?.value))

    if (type == GameType.KnowMe) {
        val myGuess = RoundRules.guess(mine[GUESS], theirs[SELF])
        val theirGuess = RoundRules.guess(theirs[GUESS], mine[SELF])
        return listOf(
            answer(stringResource(R.string.round_picked, partner), theirs[SELF], false, false),
            answer(stringResource(R.string.round_you_guessed), mine[GUESS], true, myGuess.landed),
            answer(stringResource(R.string.round_you_picked), mine[SELF], true, false),
            answer(stringResource(R.string.round_guessed, partner), theirs[GUESS], false, theirGuess.landed),
        )
    }
    val match = RoundRules.verdict(type.key, prompt).match
    val said = type == GameType.MostLikely
    return listOf(
        answer(
            stringResource(if (said) R.string.round_you_said else R.string.round_you_picked),
            mine[SELF],
            true,
            match,
        ),
        answer(
            stringResource(if (said) R.string.round_said else R.string.round_picked, partner),
            theirs[SELF],
            false,
            match,
        ),
    )
}

private val GuessResult?.landed get() = this != null && this != GuessResult.New

@Composable
@ReadOnlyComposable
internal fun verdictText(
    verdict: CardVerdict,
    prompt: RoundPrompt,
    partner: String,
): String =
    when (verdict) {
        CardVerdict.SyncBoth -> {
            stringResource(R.string.round_v_sync_both)
        }

        CardVerdict.Sync -> {
            stringResource(R.string.round_v_sync)
        }

        CardVerdict.Close -> {
            stringResource(R.string.round_v_close)
        }

        CardVerdict.NowYouKnow -> {
            stringResource(R.string.round_v_know)
        }

        CardVerdict.SamePick -> {
            stringResource(R.string.round_v_same)
        }

        CardVerdict.TinyDebate -> {
            stringResource(R.string.round_v_debate)
        }

        CardVerdict.AgreeOne -> {
            if (prompt.mine[SELF]?.value?.who == "me") {
                stringResource(R.string.round_v_agree_you)
            } else {
                stringResource(R.string.round_v_agree, partner)
            }
        }

        CardVerdict.AgreeBoth -> {
            stringResource(R.string.round_v_agree_both)
        }

        CardVerdict.BothSaidMe -> {
            stringResource(R.string.round_v_both_me)
        }

        CardVerdict.Differ -> {
            stringResource(R.string.round_v_differ)
        }

        CardVerdict.Shared -> {
            stringResource(R.string.round_v_shared)
        }

        CardVerdict.Aligned -> {
            stringResource(R.string.round_v_aligned)
        }

        CardVerdict.WorthAChat -> {
            stringResource(R.string.round_v_chat)
        }

        CardVerdict.Passed -> {
            stringResource(R.string.round_v_passed)
        }
    }

internal val CardVerdict.tone: VerdictTone
    get() =
        when (this) {
            CardVerdict.Close, CardVerdict.TinyDebate, CardVerdict.WorthAChat -> VerdictTone.Close
            CardVerdict.NowYouKnow, CardVerdict.Passed -> VerdictTone.New
            CardVerdict.BothSaidMe, CardVerdict.Differ -> VerdictTone.Fun
            else -> VerdictTone.Match
        }

@Composable
@ReadOnlyComposable
internal fun reactionLabel(reaction: GameReaction): String =
    stringResource(
        when (reaction) {
            GameReaction.Love -> R.string.round_r_love
            GameReaction.Laugh -> R.string.round_r_laugh
            GameReaction.Wow -> R.string.round_r_wow
            GameReaction.Proud -> R.string.round_r_proud
        },
    )
