package com.hypergrapher.flove.feature.games

import android.text.format.DateFormat
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.games.AreaSyncBar
import com.hypergrapher.flove.core.designsystem.games.BothFaces
import com.hypergrapher.flove.core.designsystem.games.DebateRow
import com.hypergrapher.flove.core.designsystem.games.DotMap
import com.hypergrapher.flove.core.designsystem.games.FoldCard
import com.hypergrapher.flove.core.designsystem.games.LearnedCard
import com.hypergrapher.flove.core.designsystem.games.MyFace
import com.hypergrapher.flove.core.designsystem.games.PartnerFace
import com.hypergrapher.flove.core.designsystem.games.PlayedBox
import com.hypergrapher.flove.core.designsystem.games.QuoteCard
import com.hypergrapher.flove.core.designsystem.games.ResultHeading
import com.hypergrapher.flove.core.designsystem.games.ResultHero
import com.hypergrapher.flove.core.designsystem.games.SharedChip
import com.hypergrapher.flove.core.designsystem.games.SyncRing
import com.hypergrapher.flove.core.designsystem.games.TypeMark
import com.hypergrapher.flove.core.designsystem.games.color
import com.hypergrapher.flove.core.designsystem.games.icon
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.model.games.CardVerdict
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameSummary
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.model.games.RoundRules
import com.hypergrapher.flove.core.ui.games.RatingLabels
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.nameRes
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.games.promptAreaRes
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val SELF = RoundPrompt.ROLE_SELF
private const val DEEPEST = 3
private const val GOOD_SHARE = 0.5f

private val RingTypes = setOf(GameType.KnowMe, GameType.ThisOrThat, GameType.MostLikely)
private val LineTypes = setOf(GameType.SamePage, GameType.GrowTogether)

/**
 * What we ended up with (docs/design/13-explore-games.md §7.5), and the same page when a past round is opened again:
 * the shared ring, the sections of the type, every card with my own controls, and Play again.
 */
@Composable
internal fun ResultsPage(
    page: RoundPage.Results,
    round: GameRound,
    type: GameType,
    state: RoundUiState,
    actions: RoundActions,
) {
    val summary = round.card.summary ?: GameSummary()
    val screen = Modifier.padding(horizontal = FloveTheme.spacing.screen)
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s6),
        ) {
            Hero(page.fresh, round, type, summary, state)
            if (!page.fresh) Played(round, state, screen)
            when (type) {
                GameType.KnowMe -> {
                    KnowMeSections(round, summary, state, actions, screen)
                }

                GameType.ThisOrThat -> {
                    ThisOrThatSections(round, state, screen)
                }

                GameType.MostLikely -> {
                    MostLikelySections(round, state, screen)
                }

                GameType.DeepTalk -> {
                    CallSection(round, state, actions, screen)
                }

                GameType.WishList -> {
                    WishSections(round, state, actions, screen)
                }

                GameType.SamePage, GameType.GrowTogether -> {
                    if (round.card.checkUp) {
                        GrowthSections(round, state, actions, screen)
                    } else {
                        SidesSections(round, type, state, actions, screen)
                        // the gap card can be taken to a call itself
                        if (RoundRules.gap(round) == null) CallSection(round, state, actions, screen)
                    }
                }
            }
            if (RoundPages.together(round)) {
                OwnAnswers(round, state, actions, screen)
            } else {
                Cards(round, type, state, actions, screen)
            }
            ResultActions(page.fresh, round, state, actions, screen)
        }
        FloatingClose(actions.onLeave)
    }
}

@Composable
private fun Hero(
    fresh: Boolean,
    round: GameRound,
    type: GameType,
    summary: GameSummary,
    state: RoundUiState,
) {
    val inSync = summary.total > 0 && summary.count >= summary.total * GOOD_SHARE
    val good = if (RoundPages.together(round)) summary.count > 0 else inSync || summary.bothMe > 0
    val title = heroTitle(type, round, summary)
    ResultHero(
        type,
        stringResource(R.string.round_eyebrow, stringResource(type.nameRes), round.card.title),
        title,
        heroLine(type, summary, round),
        celebrate = if (fresh && good) 1 else 0,
    ) {
        val lines = if (type in LineTypes) roundLines(round, state.people.partner) else emptyList()
        if (lines.isNotEmpty()) {
            DotMap(lines)
        } else if (type !in RingTypes || summary.total == 0) {
            TypeMark(type, size = FloveTheme.sizes.letterEnvelope)
        } else {
            SyncRing(summary.count, summary.total, ringLabel(type, summary.total), state.people.faces, title)
        }
    }
}

@Composable
private fun heroTitle(
    type: GameType,
    round: GameRound,
    s: GameSummary,
): String =
    when (type) {
        GameType.KnowMe -> {
            stringResource(R.string.round_res_know, s.count, s.total)
        }

        GameType.ThisOrThat -> {
            stringResource(R.string.round_res_tot, s.count, s.total)
        }

        GameType.MostLikely -> {
            stringResource(R.string.round_res_ml, s.count, s.total)
        }

        GameType.WishList -> {
            if (s.count == 0) {
                stringResource(R.string.round_wish_none)
            } else {
                pluralStringResource(R.plurals.round_wish_title, s.count, s.count)
            }
        }

        GameType.SamePage, GameType.GrowTogether -> {
            when {
                !round.card.checkUp -> stringResource(R.string.round_res_sides, s.count, s.total)
                s.count == 0 -> stringResource(R.string.round_res_check_none)
                else -> pluralStringResource(R.plurals.round_res_check, s.count, s.count)
            }
        }

        GameType.DeepTalk -> {
            stringResource(
                when (round.prompts.maxOfOrNull { it.depth }) {
                    DEEPEST -> R.string.round_res_deep_3
                    2 -> R.string.round_res_deep_2
                    else -> R.string.round_res_deep_1
                },
            )
        }
    }

@Composable
private fun heroLine(
    type: GameType,
    s: GameSummary,
    round: GameRound,
): String =
    when {
        type == GameType.WishList -> {
            stringResource(if (s.count > 0) R.string.round_line_wish else R.string.round_wish_none_text)
        }

        round.card.checkUp -> {
            stringResource(if (s.count > 0) R.string.round_line_check else R.string.round_line_check_none)
        }

        type in LineTypes && s.total > 0 -> {
            stringResource(if (s.gap == null) R.string.round_line_sides_all else R.string.round_line_sides)
        }

        s.total == 0 || (type == GameType.DeepTalk && s.count == 0) -> {
            stringResource(R.string.round_line_none)
        }

        type == GameType.KnowMe && s.new == 0 -> {
            stringResource(R.string.round_line_know_all)
        }

        type == GameType.KnowMe -> {
            pluralStringResource(R.plurals.round_line_know, s.new, s.new)
        }

        type == GameType.ThisOrThat && s.debates == 0 -> {
            stringResource(R.string.round_line_tot_all)
        }

        type == GameType.ThisOrThat -> {
            pluralStringResource(R.plurals.round_line_tot, s.debates, s.debates)
        }

        type == GameType.MostLikely && s.bothMe == 0 -> {
            stringResource(R.string.round_line_ml_none)
        }

        type == GameType.MostLikely -> {
            pluralStringResource(R.plurals.round_line_ml, s.bothMe, s.bothMe)
        }

        else -> {
            pluralStringResource(R.plurals.round_line_deep, s.count, s.count)
        }
    }

@Composable
private fun ringLabel(
    type: GameType,
    total: Int,
): String =
    stringResource(
        when (type) {
            GameType.KnowMe -> R.string.round_ring_guesses
            GameType.ThisOrThat -> R.string.round_ring_same
            else -> R.string.round_ring_agree
        },
        total,
    )

/** When each of us played, each in their own local time. */
@Composable
private fun Played(
    round: GameRound,
    state: RoundUiState,
    modifier: Modifier,
) {
    val mine = round.card.myFinishedAt ?: return
    val theirs = round.card.partnerFinishedAt ?: return
    val partner = state.people.partner
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        val box = Modifier.weight(1f).fillMaxHeight()
        PlayedBox(
            stringResource(R.string.round_you),
            timeText(mine, ZoneId.systemDefault()),
            { MyFace(state.people.faces, AvatarSize.Sm) },
            box,
        )
        PlayedBox(
            partner,
            timeText(theirs, state.people.partnerZone ?: ZoneId.systemDefault()),
            { PartnerFace(state.people.faces, AvatarSize.Sm) },
            box,
        )
    }
}

@Composable
private fun timeText(
    at: Instant,
    zone: ZoneId,
): String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    return remember(at, zone, context, locale) {
        val skeleton = if (DateFormat.is24HourFormat(context)) "MMMdHm" else "MMMdhma"
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(at.atZone(zone))
    }
}

@Composable
private fun KnowMeSections(
    round: GameRound,
    summary: GameSummary,
    state: RoundUiState,
    actions: RoundActions,
    modifier: Modifier,
) {
    val partner = state.people.partner
    val (aboutMe, aboutPartner) = summary.learned.partition { it.about == state.people.myId }
    val c = FloveTheme.colors
    if (aboutPartner.isNotEmpty()) {
        Section {
            ResultHeading(
                FloveIcons.Sparkles,
                stringResource(R.string.round_sec_new, partner),
                c.violet2,
                modifier,
                stringResource(R.string.round_sec_new_note),
                aboutPartner.size,
            )
            LearnedRail(round, aboutPartner, false, partner, actions)
        }
    }
    if (aboutMe.isNotEmpty()) {
        Section {
            ResultHeading(
                FloveIcons.HeartHandshake,
                stringResource(R.string.round_sec_learned, partner),
                c.rose,
                modifier,
                count = aboutMe.size,
            )
            LearnedRail(round, aboutMe, true, partner, actions)
        }
    }
    val areas =
        round.body.areaSync
            .orEmpty()
            .filterValues { it.total > 0 }
            .entries
            .sortedByDescending { it.value.total }
    if (areas.isNotEmpty()) {
        Section(modifier) {
            ResultHeading(
                FloveIcons.ChartNoAxesColumn,
                stringResource(R.string.round_sec_area),
                c.violet2,
                note = stringResource(R.string.round_sec_area_note),
            )
            areas.forEachIndexed { i, (area, sync) ->
                val name = promptAreaRes(area) ?: return@forEachIndexed
                AreaSyncBar(
                    stringResource(name),
                    stringResource(R.string.round_area_value, sync.same, sync.total),
                    sync.same,
                    sync.total,
                    GameType.KnowMe.color,
                    index = i,
                )
            }
        }
    }
}

@Composable
private fun LearnedRail(
    round: GameRound,
    learned: List<com.hypergrapher.flove.core.model.games.LearnedItem>,
    aboutMe: Boolean,
    partner: String,
    actions: RoundActions,
) {
    Row(
        Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = FloveTheme.spacing.screen)
            .height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        learned.forEachIndexed { i, item ->
            val prompt = round.prompt(item.id) ?: return@forEachIndexed
            LearnedCard(
                prompt.question(partner, if (aboutMe) SELF else RoundPrompt.ROLE_GUESS),
                prompt.body.words(item.value, aboutMe, partner),
                Modifier.fillMaxHeight(),
                i,
                if (aboutMe) FloveTheme.colors.rose else FloveTheme.colors.violet2,
                prompt.body.icon(item.value) ?: FloveIcons.Sparkles,
                { actions.onThread(prompt.id) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThisOrThatSections(
    round: GameRound,
    state: RoundUiState,
    modifier: Modifier,
) {
    val byVerdict = round.prompts.groupBy { RoundRules.verdict(round.card.typeKey, it) }
    val debates = byVerdict[CardVerdict.TinyDebate].orEmpty()
    val same = byVerdict[CardVerdict.SamePick].orEmpty()
    if (debates.isNotEmpty()) {
        Section(modifier) {
            ResultHeading(
                FloveIcons.Swords,
                stringResource(R.string.round_sec_debates),
                GameType.ThisOrThat.color,
                note = stringResource(R.string.round_sec_debates_note),
                count = debates.size,
            )
            debates.forEachIndexed { i, p ->
                val mine = p.mine[SELF]?.value
                val theirs = p.theirs[SELF]?.value
                DebateRow(
                    p.body.labelOf(mine?.option).orEmpty(),
                    p.body.labelOf(theirs?.option).orEmpty(),
                    p.body.icon(mine) ?: FloveIcons.Sparkle,
                    p.body.icon(theirs) ?: FloveIcons.Sparkle,
                    state.people.faces,
                    index = i,
                )
            }
        }
    }
    if (same.isNotEmpty()) {
        Section(modifier) {
            ResultHeading(
                FloveIcons.Heart,
                stringResource(R.string.round_sec_same),
                FloveTheme.colors.rose,
                count = same.size,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
                verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
            ) {
                same.forEachIndexed { i, p ->
                    val value = p.mine[SELF]?.value
                    SharedChip(
                        p.body.labelOf(value?.option).orEmpty(),
                        p.body.icon(value) ?: FloveIcons.Heart,
                        index = i,
                    )
                }
            }
        }
    }
}

@Composable
private fun MostLikelySections(
    round: GameRound,
    state: RoundUiState,
    modifier: Modifier,
) {
    val partner = state.people.partner
    val faces = state.people.faces
    val byVerdict = round.prompts.groupBy { RoundRules.verdict(round.card.typeKey, it) }
    val agreed = byVerdict[CardVerdict.AgreeOne].orEmpty()
    val (me, them) = agreed.partition { it.mine[SELF]?.value?.who == "me" }
    val both = byVerdict[CardVerdict.AgreeBoth].orEmpty()
    val saidMe = byVerdict[CardVerdict.BothSaidMe].orEmpty()
    val differ = byVerdict[CardVerdict.Differ].orEmpty()
    val pink = GameType.MostLikely.color
    if (saidMe.isNotEmpty()) {
        Section(modifier) {
            ResultHeading(FloveIcons.PartyPopper, stringResource(R.string.round_sec_both_me), pink, count = saidMe.size)
            Traits(saidMe, pink) { BothFaces(faces) }
        }
    }
    if (agreed.isNotEmpty() || both.isNotEmpty()) {
        Section(modifier) {
            ResultHeading(
                FloveIcons.Heart,
                stringResource(R.string.round_sec_portrait),
                FloveTheme.colors.rose,
                note = stringResource(R.string.round_sec_portrait_note),
            )
            Portrait(stringResource(R.string.round_por_partner, partner), them, FloveTheme.colors.rose) {
                PartnerFace(faces, AvatarSize.Xs)
            }
            Portrait(stringResource(R.string.round_por_me), me, FloveTheme.colors.violet2) {
                MyFace(faces, AvatarSize.Xs)
            }
            Portrait(stringResource(R.string.round_por_both), both, pink) { BothFaces(faces) }
        }
    }
    if (differ.isNotEmpty()) {
        Section(modifier) {
            ResultHeading(
                FloveIcons.Utensils,
                stringResource(R.string.round_sec_argue),
                GameType.ThisOrThat.color,
                count = differ.size,
            )
            Traits(differ, GameType.ThisOrThat.color) { BothFaces(faces) }
        }
    }
}

@Composable
private fun Portrait(
    title: String,
    prompts: List<RoundPrompt>,
    accent: androidx.compose.ui.graphics.Color,
    face: @Composable () -> Unit,
) {
    if (prompts.isEmpty()) return
    Text(title, style = FloveTheme.type.label, color = FloveTheme.colors.text2)
    Traits(prompts, accent, face)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Traits(
    prompts: List<RoundPrompt>,
    accent: androidx.compose.ui.graphics.Color,
    face: @Composable () -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        prompts.forEachIndexed { i, p ->
            SharedChip(p.body.self, FloveIcons.Heart, accent = accent, index = i, leading = face)
        }
    }
}

@Composable
private fun CallSection(
    round: GameRound,
    state: RoundUiState,
    actions: RoundActions,
    modifier: Modifier,
) {
    val prompt = RoundRules.callPrompt(round) ?: return
    val question = prompt.question(state.people.partner)
    Section(modifier) {
        ResultHeading(FloveIcons.PhoneCall, stringResource(R.string.round_sec_call), FloveTheme.colors.rose)
        QuoteCard(question, stringResource(R.string.round_call_note), FloveTheme.colors.rose) {
            FloveButton(
                stringResource(R.string.round_call_button),
                { actions.onPlanCall(question) },
                variant = FloveButtonVariant.Soft,
                leadingIcon = FloveIcons.CalendarPlus,
            )
        }
    }
}

/** Every card of the round; mine to take back or keep to myself. */
@Composable
private fun Cards(
    round: GameRound,
    type: GameType,
    state: RoundUiState,
    actions: RoundActions,
    modifier: Modifier,
) {
    val deep = type == GameType.DeepTalk
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Section(modifier) {
        ResultHeading(
            if (deep) FloveIcons.Footprints else FloveIcons.Layers,
            stringResource(if (deep) R.string.round_sec_ladder else R.string.round_sec_cards),
            type.color,
            note = stringResource(if (deep) R.string.round_sec_ladder_note else R.string.round_sec_cards_note),
        )
        round.prompts.forEach { prompt ->
            if (deep) {
                OpenCard(prompt, type, state, actions) { OwnAnswer(prompt, state, actions) }
                return@forEach
            }
            val verdict = RoundRules.verdict(type.key, prompt)
            val expanded = open == prompt.id
            FoldCard(
                prompt.listQuestion(type, state.people.partner),
                if (verdict.match) FloveIcons.Heart else FloveIcons.Sparkles,
                if (verdict.match) FloveTheme.colors.rose else FloveTheme.colors.violet2,
                expanded,
                stringResource(if (expanded) R.string.round_expanded else R.string.round_collapsed),
                { open = if (expanded) null else prompt.id },
            ) {
                if (type in LineTypes) {
                    Sides(prompt, type, state)
                    Reactions(prompt, state, actions)
                } else {
                    CardBack(prompt, verdict, type, state, actions)
                }
                OwnAnswer(prompt, state, actions)
            }
        }
    }
}

/** Wishes and ratings: only what I said myself, with nothing about the partner's side. */
@Composable
private fun OwnAnswers(
    round: GameRound,
    state: RoundUiState,
    actions: RoundActions,
    modifier: Modifier,
) {
    val answered = round.prompts.filter { it.mine[SELF]?.value != null }
    if (answered.isEmpty()) return
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val partner = state.people.partner
    Section(modifier) {
        ResultHeading(
            FloveIcons.Lock,
            stringResource(R.string.round_sec_own),
            FloveTheme.colors.text2,
            note = stringResource(R.string.round_sec_own_note, partner),
        )
        answered.forEach { prompt ->
            val expanded = open == prompt.id
            FoldCard(
                prompt.question(partner),
                optionIcon(prompt.body.icon),
                FloveTheme.colors.text2,
                expanded,
                stringResource(if (expanded) R.string.round_expanded else R.string.round_collapsed),
                { open = if (expanded) null else prompt.id },
            ) {
                Text(
                    prompt.ownWords(partner),
                    style = FloveTheme.type.label,
                    color = FloveTheme.colors.text,
                )
                OwnAnswer(prompt, state, actions)
            }
        }
    }
}

@Composable
private fun RoundPrompt.ownWords(partner: String): String {
    val rating = mine[SELF]?.value?.n?.takeIf { kind == RoundRules.KIND_AREA }
    return rating?.let { RatingLabels.getOrNull(it - 1) }?.let { stringResource(it) }
        ?: body.words(mine[SELF], true, partner)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OwnAnswer(
    prompt: RoundPrompt,
    state: RoundUiState,
    actions: RoundActions,
) {
    val mine = prompt.mine.values.filter { it.value != null }
    if (mine.isEmpty()) return
    val private = mine.all { it.private }
    Column(
        Modifier.padding(top = FloveTheme.spacing.s2),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        ) {
            FloveChip(
                stringResource(R.string.round_private),
                private,
                { actions.onKeepPrivate(prompt, !private) },
                icon = FloveIcons.EyeOff,
            )
            FloveChip(
                stringResource(R.string.round_delete),
                false,
                { actions.onSheet(RoundSheet.DeleteAnswer(prompt.id)) },
                icon = FloveIcons.Trash2,
            )
        }
        if (private) {
            Text(
                stringResource(R.string.round_private_note, state.people.partner),
                style = FloveTheme.type.caption,
                color = FloveTheme.colors.text2,
            )
        }
    }
}

@Composable
private fun ResultActions(
    fresh: Boolean,
    round: GameRound,
    state: RoundUiState,
    actions: RoundActions,
    modifier: Modifier,
) {
    val left = round.body.deckInfo?.fresh ?: 0
    Column(
        modifier.padding(bottom = FloveTheme.spacing.s8),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        if (round.card.checkUp) {
            NextCheckUp(round, actions)
        } else {
            FloveButton(
                stringResource(if (left > 0) R.string.round_again else R.string.round_again_seen),
                actions.onPlayAgain,
                Modifier.fillMaxWidth(),
                leadingIcon = FloveIcons.Repeat,
                loading = state.busy,
            )
        }
        if (!round.card.checkUp) {
            Text(
                if (left > 0) {
                    pluralStringResource(R.plurals.round_again_note, left, left)
                } else {
                    stringResource(R.string.round_again_all)
                },
                Modifier.fillMaxWidth(),
                style = FloveTheme.type.caption,
                color = FloveTheme.colors.text2,
                textAlign = TextAlign.Center,
            )
        }
        if (fresh) {
            Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
                FloveButton(
                    stringResource(R.string.round_games),
                    actions.onHistory,
                    Modifier.weight(1f),
                    variant = FloveButtonVariant.Tonal,
                )
                FloveButton(
                    stringResource(R.string.round_done),
                    actions.onLeave,
                    Modifier.weight(1f),
                    variant = FloveButtonVariant.Tonal,
                )
            }
        }
    }
}

@Composable
internal fun Section(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    content = content,
)
