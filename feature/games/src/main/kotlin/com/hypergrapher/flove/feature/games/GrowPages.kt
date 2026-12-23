package com.hypergrapher.flove.feature.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.games.AnswerBubble
import com.hypergrapher.flove.core.designsystem.games.AreaPicker
import com.hypergrapher.flove.core.designsystem.games.AreaRater
import com.hypergrapher.flove.core.designsystem.games.GameOption
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.ParticleBurst
import com.hypergrapher.flove.core.designsystem.games.ParticleKind
import com.hypergrapher.flove.core.designsystem.games.ResultHeading
import com.hypergrapher.flove.core.designsystem.games.SegmentProgress
import com.hypergrapher.flove.core.designsystem.games.SharedChip
import com.hypergrapher.flove.core.designsystem.games.WishField
import com.hypergrapher.flove.core.designsystem.games.color
import com.hypergrapher.flove.core.designsystem.games.icon
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.model.games.ExperimentWish
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.model.games.RoundRules
import com.hypergrapher.flove.core.ui.games.ExperimentActions
import com.hypergrapher.flove.core.ui.games.ExperimentPanel
import com.hypergrapher.flove.core.ui.games.RatingLabels
import com.hypergrapher.flove.core.ui.games.dayText
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.games.wishText
import kotlin.collections.List

/** Lower-rated areas come first when I pick one to grow: 4 is "Wish we had more". */
private fun byNeed(round: GameRound): List<RoundPrompt> =
    round.prompts.sortedByDescending { it.mine[RoundPrompt.ROLE_SELF]?.value?.n ?: 0 }

/** The three short steps of a check-up (docs/design/13-explore-games.md §7.6.7). */
@Composable
internal fun CheckUpPage(
    stage: CheckUpStage,
    round: GameRound,
    state: RoundUiState,
    actions: RoundActions,
) {
    val steps = CheckUpStage.entries.size
    RoundFrame(
        round.card.title,
        stringResource(R.string.round_check_step, stage.ordinal + 1, steps),
        actions,
        footer = { CheckUpFooter(stage, round, state, actions) },
    ) {
        SegmentProgress(
            stage.ordinal,
            steps,
            GameType.GrowTogether.color,
            stringResource(R.string.round_check_step, stage.ordinal + 1, steps),
        )
        when (stage) {
            CheckUpStage.Rate -> RateStep(round, state, actions)
            CheckUpStage.Pick -> PickStep(round, state, actions)
            CheckUpStage.Wish -> WishStep(round, state, actions)
        }
    }
}

@Composable
private fun StepTitle(
    title: String,
    text: String,
) = Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
    Text(
        title,
        Modifier.semantics { heading() },
        style = FloveTheme.type.gameTitle,
        color = FloveTheme.colors.text,
    )
    Text(text, style = FloveTheme.type.body, color = FloveTheme.colors.text2)
}

@Composable
private fun RateStep(
    round: GameRound,
    state: RoundUiState,
    actions: RoundActions,
) {
    val partner = state.people.partner
    PartnerLine(round, state)
    StepTitle(stringResource(R.string.round_check_rate), stringResource(R.string.round_check_rate_text))
    KindNote(AnnotatedString(stringResource(R.string.round_check_private, partner)), FloveIcons.EyeOff)
    val labels = RatingLabels.map { stringResource(it) }
    round.prompts.forEachIndexed { i, prompt ->
        AreaRater(
            prompt.question(partner),
            optionIcon(prompt.body.icon),
            prompt.mine[RoundPrompt.ROLE_SELF]?.value?.n,
            { actions.onRate(prompt.id, it) },
            labels,
            GameType.GrowTogether.color,
            index = i,
        )
    }
}

@Composable
private fun PickStep(
    round: GameRound,
    state: RoundUiState,
    actions: RoundActions,
) {
    StepTitle(stringResource(R.string.round_check_pick), stringResource(R.string.round_check_pick_text))
    // the order must not change under my finger
    val areas = remember(round.card.id) { byNeed(round) }
    AreaPicker(
        areas.map { GameOption(it.key.orEmpty(), it.question(state.people.partner), optionIcon(it.body.icon)) },
        state.focus,
        { actions.onDraft(RoundUiState.FOCUS, it) },
        GameType.GrowTogether.color,
    )
}

@Composable
private fun WishStep(
    round: GameRound,
    state: RoundUiState,
    actions: RoundActions,
) {
    val partner = state.people.partner
    val area = round.prompts.firstOrNull { it.key == state.focus }
    StepTitle(
        stringResource(R.string.round_check_wish),
        stringResource(R.string.round_check_wish_text, partner),
    )
    if (area != null) {
        SharedChip(
            area.question(partner),
            optionIcon(area.body.icon),
            accent = GameType.GrowTogether.color,
        )
    }
    WishField(
        state.wish,
        { actions.onDraft(RoundUiState.WISH, it) },
        stringResource(R.string.round_check_prefix),
        stringResource(R.string.round_check_placeholder),
        RoundUiState.MAX_WISH,
    )
}

@Composable
private fun CheckUpFooter(
    stage: CheckUpStage,
    round: GameRound,
    state: RoundUiState,
    actions: RoundActions,
) {
    val open = round.prompts.count { !it.answeredBy(round.roles) }
    val rated = round.prompts.any { it.mine[RoundPrompt.ROLE_SELF]?.value != null }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        if (stage != CheckUpStage.Rate) {
            FloveIconButton(FloveIcons.ArrowLeft, stringResource(R.string.round_cd_back), actions.onBack, filled = true)
        } else if (open > 0 && rated) {
            FloveButton(
                stringResource(R.string.round_check_leave),
                actions.onPassRest,
                variant = FloveButtonVariant.Ghost,
            )
        }
        FloveButton(
            stringResource(if (stage == CheckUpStage.Wish) R.string.round_check_finish else R.string.round_next),
            actions.onStage,
            Modifier.weight(1f),
            enabled =
                when (stage) {
                    CheckUpStage.Rate -> open == 0
                    CheckUpStage.Pick -> state.focus != null
                    CheckUpStage.Wish -> state.wish.isNotBlank()
                },
        )
    }
}

// --- Together

/** Our strengths first, then what each of us would love (docs/design/13-explore-games.md §7.6.7). */
@Composable
internal fun GrowthPage(
    round: GameRound,
    state: RoundUiState,
    actions: RoundActions,
) {
    var burst by remember { mutableIntStateOf(0) }
    val strengths = RoundRules.named(round)
    var celebrated by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!celebrated && strengths.isNotEmpty()) burst = 1
        celebrated = true
    }
    RoundFrame(
        round.card.title,
        stringResource(R.string.round_sub_growth),
        actions,
        footer = {
            if (round.body.experiment == null && experimentWishes(state).isNotEmpty()) {
                FloveButton(
                    stringResource(R.string.round_exp_make),
                    { actions.onSheet(RoundSheet.ChooseWish) },
                    Modifier.fillMaxWidth(),
                    leadingIcon = FloveIcons.FlaskConical,
                )
                FloveButton(
                    stringResource(R.string.round_exp_later),
                    actions.onNextCard,
                    Modifier.fillMaxWidth(),
                    variant = FloveButtonVariant.Ghost,
                )
            } else {
                FloveButton(stringResource(R.string.round_see_results), actions.onNextCard, Modifier.fillMaxWidth())
            }
        },
    ) {
        GentleNote(round, actions.onRepairGuide)
        if (strengths.isNotEmpty()) StrengthsHero(strengths.size)
        Box {
            Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
                Strengths(round, state)
            }
            ParticleBurst(ParticleKind.Hearts, burst, Modifier.matchParentSize())
        }
        Section(Modifier.padding(top = FloveTheme.spacing.s4)) { Wishes(round, state) }
        KindNote(AnnotatedString(stringResource(R.string.round_growth_private)), FloveIcons.EyeOff)
    }
}

/** "Strengths first": how many areas we both feel strong in (mockup `.rhero`). */
@Composable
private fun StrengthsHero(count: Int) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(R.string.round_growth_eyebrow).uppercase(),
            style = FloveTheme.type.eyebrow,
            color = FloveTheme.colors.mint,
        )
        Centered(
            pluralStringResource(R.plurals.round_growth_hero, count, count),
            FloveTheme.type.gameTitle,
            FloveTheme.colors.text,
        )
    }
}

/** When most of it feels hard for both of us, say so kindly before anything else. */
@Composable
internal fun GentleNote(
    round: GameRound,
    onRepairGuide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (round.card.summary?.gentle != true) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        KindNote(
            AnnotatedString(stringResource(R.string.round_gentle)),
            FloveIcons.HandHeart,
            tint = GameType.GrowTogether.color,
        )
        FloveButton(
            stringResource(R.string.round_gentle_guide),
            onRepairGuide,
            variant = FloveButtonVariant.Ghost,
            leadingIcon = FloveIcons.LifeBuoy,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Strengths(
    round: GameRound,
    state: RoundUiState,
) {
    val strengths = RoundRules.named(round)
    if (strengths.isEmpty()) return
    ResultHeading(
        FloveIcons.Sparkles,
        stringResource(R.string.round_sec_strengths),
        FloveTheme.colors.mint,
        note = stringResource(R.string.round_sec_strengths_note),
        count = strengths.size,
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        strengths.forEachIndexed { i, area ->
            SharedChip(
                area.question(state.people.partner),
                optionIcon(area.body.icon),
                accent = FloveTheme.colors.mint,
                index = i,
            )
        }
    }
}

@Composable
internal fun Wishes(
    round: GameRound,
    state: RoundUiState,
) {
    val growth = round.body.growth ?: return
    val match = round.card.summary?.match == true
    ResultHeading(
        FloveIcons.Sprout,
        stringResource(R.string.round_sec_growth),
        GameType.GrowTogether.color,
        note = stringResource(R.string.round_growth_match).takeIf { match },
    )
    val partner = state.people.partner
    listOf(true to growth.mine, false to growth.theirs).forEach { (mine, wish) ->
        if (wish == null) return@forEach
        val area = round.prompts.firstOrNull { it.key == wish.focusArea }?.question(partner)
        AnswerBubble(
            wishText(wish.wish),
            listOfNotNull(if (mine) stringResource(R.string.round_you) else partner, area).joinToString(" · "),
            mine = mine,
            index = if (mine) 1 else 2,
        )
    }
}

/** The two wishes of this check-up, for the sheet that turns one of them into an experiment. */
internal fun experimentWishes(state: RoundUiState): List<ExperimentWish> {
    val round = state.round
    val growth = round?.body?.growth
    val wishes = listOf(state.people.myId to growth?.mine, state.people.partnerId to growth?.theirs)
    return wishes.mapNotNull { (id, wish) ->
        if (wish == null) return@mapNotNull null
        val area = round?.prompts?.firstOrNull { it.key == wish.focusArea }
        ExperimentWish(id, wish.focusArea, wish.wish, area?.body?.self, area?.body?.icon)
    }
}

@Composable
internal fun GrowthSections(
    round: GameRound,
    state: RoundUiState,
    actions: RoundActions,
    modifier: Modifier,
) {
    GentleNote(round, actions.onRepairGuide, modifier)
    val experiment = round.body.experiment
    if (experiment != null) {
        ExperimentPanel(
            experiment,
            state.people,
            ExperimentActions(onChange = { actions.onSheet(RoundSheet.ChooseWish) }, busy = state.busy),
            modifier,
            ask = false,
        )
    } else if (experimentWishes(state).isNotEmpty()) {
        FloveButton(
            stringResource(R.string.round_exp_make),
            { actions.onSheet(RoundSheet.ChooseWish) },
            modifier.fillMaxWidth(),
            leadingIcon = FloveIcons.FlaskConical,
        )
    }
    if (RoundRules.named(round).isNotEmpty()) Section(modifier) { Strengths(round, state) }
    Section(modifier) { Wishes(round, state) }
}

/** After a check-up there is nothing to play again right away; it says when the next one is free. */
@Composable
internal fun NextCheckUp(
    round: GameRound,
    actions: RoundActions,
) {
    val free = round.body.deckInfo?.freeFrom
    if (free == null) {
        FloveButton(
            stringResource(R.string.round_check_again),
            actions.onPlayAgain,
            Modifier.fillMaxWidth(),
            leadingIcon = FloveIcons.Repeat,
        )
        return
    }
    FloveButton(
        stringResource(R.string.round_check_next, dayText(free)),
        actions.onPremium,
        Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Tonal,
        leadingIcon = FloveIcons.CalendarCheck,
    )
}
