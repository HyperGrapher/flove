package com.hypergrapher.flove.feature.songgames

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.data.PendingHum
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.games.GameHero
import com.hypergrapher.flove.core.designsystem.games.GameStep
import com.hypergrapher.flove.core.designsystem.games.HeroMark
import com.hypergrapher.flove.core.designsystem.games.HeroPill
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.MyFace
import com.hypergrapher.flove.core.designsystem.games.PartnerFace
import com.hypergrapher.flove.core.designsystem.games.StepList
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.HumProblem
import com.hypergrapher.flove.core.model.music.RoundStage
import com.hypergrapher.flove.core.model.music.RoundVerdict
import com.hypergrapher.flove.core.ui.games.dayText
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.partner

data class HumActions(
    val onBack: () -> Unit = {},
    val onRecord: () -> Unit = {},
    val onRound: (String) -> Unit = {},
    val onRetry: (String) -> Unit = {},
    val onDiscard: (String) -> Unit = {},
    val onPremium: () -> Unit = {},
)

/** How a round goes, what waits for me, and every round so far (docs/design/14-music.md 6.1). */
@Composable
internal fun HumRoute(
    routes: SongGameRoutes,
    viewModel: HumViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    HumContent(
        state,
        HumActions(
            onBack = routes.onBack,
            onRecord = { routes.onRecord(null, null) },
            onRound = routes.onRound,
            onRetry = viewModel::retry,
            onDiscard = viewModel::discard,
            onPremium = routes.onPremium,
        ),
    )
}

@Composable
fun HumContent(
    state: HumUi,
    actions: HumActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val scroll = rememberScrollState()
    Column(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        Box(Modifier.weight(1f)) {
            Column(Modifier.verticalScroll(scroll).padding(bottom = spacing.s4)) {
                HumHero()
                Column(
                    Modifier.padding(horizontal = spacing.screen),
                    verticalArrangement = Arrangement.spacedBy(spacing.s3),
                ) {
                    WhatWaits(state, actions)
                    HowItGoes(state.people.partner)
                    PastRounds(state, actions)
                    if (state.offline) {
                        Text(
                            stringResource(R.string.hum_offline),
                            style = FloveTheme.type.small,
                            color = FloveTheme.colors.text2,
                        )
                    }
                }
            }
            FloveTopBar("", onBack = actions.onBack, scrolled = scroll.value > 0)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = spacing.screen)
                .padding(top = spacing.s2, bottom = spacing.s4),
            verticalArrangement = Arrangement.spacedBy(spacing.s2),
        ) {
            if (state.full) {
                WeekIsFull(state, actions.onPremium)
            } else {
                FloveButton(
                    stringResource(R.string.hum_start),
                    actions.onRecord,
                    Modifier.fillMaxWidth(),
                    size = FloveButtonSize.Large,
                    leadingIcon = FloveIcons.Mic,
                )
            }
        }
    }
}

@Composable
private fun HumHero() =
    GameHero(
        HeroMark(FloveTheme.colors.rose, null) { SceneArt(Scene.Hum, size = FloveTheme.sizes.sceneHero) },
        stringResource(R.string.hum_eyebrow),
        stringResource(R.string.hum_title),
        stringResource(R.string.hum_line),
        listOf(
            HeroPill(FloveIcons.Clock, stringResource(R.string.hum_pill_time)),
            HeroPill(FloveIcons.Users, stringResource(R.string.hum_pill_any)),
        ),
    )

@Composable
private fun ColumnScope.WhatWaits(
    state: HumUi,
    actions: HumActions,
) {
    if (state.waiting.isNotEmpty()) {
        SectionHeader(stringResource(R.string.hum_waiting))
        state.waiting.forEachIndexed { i, round ->
            RoundRow(state.people, round, Modifier.cardIn(i)) { actions.onRound(round.id) }
        }
    }
    state.pending.forEach { PendingRow(state.people.partner, it, actions) }
}

@Composable
private fun HowItGoes(partner: String) {
    SectionHeader(stringResource(R.string.hum_how), Modifier.padding(top = FloveTheme.spacing.s3))
    StepList(
        listOf(
            GameStep(FloveIcons.Mic, stringResource(R.string.hum_step1), stringResource(R.string.hum_step1_text)),
            GameStep(
                FloveIcons.Ear,
                stringResource(R.string.hum_step2, partner),
                stringResource(R.string.hum_step2_text),
            ),
            GameStep(
                FloveIcons.Repeat,
                stringResource(R.string.hum_step3),
                stringResource(R.string.hum_step3_text, partner),
            ),
        ),
        FloveTheme.colors.rose,
    )
    KindNote(AnnotatedString(stringResource(R.string.hum_private)), FloveIcons.Lock)
}

@Composable
private fun ColumnScope.PastRounds(
    state: HumUi,
    actions: HumActions,
) {
    if (state.others.isEmpty()) return
    SectionHeader(stringResource(R.string.hum_rounds), Modifier.padding(top = FloveTheme.spacing.s3))
    state.others.forEach { round -> RoundRow(state.people, round) { actions.onRound(round.id) } }
}

@Composable
private fun WeekIsFull(
    state: HumUi,
    onPremium: () -> Unit,
) {
    val monday = state.week?.nextMonday ?: return
    Text(
        stringResource(R.string.hum_full, dayText(monday)),
        Modifier.fillMaxWidth(),
        style = FloveTheme.type.small,
        color = FloveTheme.colors.text2,
        textAlign = TextAlign.Center,
    )
    FloveButton(
        stringResource(R.string.hum_no_limit),
        onPremium,
        Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Premium,
        leadingIcon = FloveIcons.Crown,
    )
}

/** One round in the list: whose hum it is, and what it is waiting for or how it ended. */
@Composable
private fun RoundRow(
    people: GamePeople,
    round: GuessRound,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = FloveTheme.colors
    val mine = round.sender == people.myId
    val waits = round.waitsFor(people.myId)
    FloveCard(
        modifier.fillMaxWidth(),
        onClick = onClick,
        accent = if (mine) c.violet2 else c.rose,
        edge = waits,
        padding = FloveTheme.spacing.s3,
    ) {
        Row(
            Modifier.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            if (mine) MyFace(people.faces, AvatarSize.Md) else PartnerFace(people.faces, AvatarSize.Md)
            Column(Modifier.weight(1f)) {
                Text(
                    round.title ?: stringResource(R.string.round_from_partner, people.partner),
                    style = FloveTheme.type.body.copy(fontWeight = FontWeight.Bold),
                    color = c.text,
                )
                Text(
                    round.line(people),
                    style = FloveTheme.type.small,
                    color = if (waits) c.roseText else c.text2,
                )
            }
            Icon(FloveIcons.ChevronRight, null, Modifier.size(FloveTheme.sizes.chevron), tint = c.text3)
        }
    }
}

@Composable
internal fun GuessRound.line(people: GamePeople): String {
    val partner = people.partner
    return when (stage(people.myId)) {
        RoundStage.Guess -> stringResource(R.string.round_line_guess)
        RoundStage.Judge -> stringResource(R.string.round_line_judge, partner)
        RoundStage.Wait -> stringResource(R.string.round_line_wait, partner)
        RoundStage.Asked -> stringResource(R.string.round_line_asked, partner)
        RoundStage.Result -> resultLine(sender == people.myId, partner)
    }
}

@Composable
private fun GuessRound.resultLine(
    mine: Boolean,
    partner: String,
): String =
    when (verdict) {
        RoundVerdict.Yes -> {
            if (mine) {
                stringResource(R.string.round_line_they_got_it, partner)
            } else {
                stringResource(R.string.round_line_you_got_it)
            }
        }

        RoundVerdict.Close -> {
            stringResource(R.string.round_line_close)
        }

        else -> {
            if (mine) {
                stringResource(R.string.round_line_they_know, partner)
            } else {
                stringResource(R.string.round_line_known)
            }
        }
    }

/** A hum that hasn't left this phone. */
@Composable
private fun PendingRow(
    partner: String,
    hum: PendingHum,
    actions: HumActions,
) = FloveCard(Modifier.fillMaxWidth(), accent = FloveTheme.colors.violet2, padding = FloveTheme.spacing.s3) {
    val c = FloveTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            IconTile(FloveIcons.Send)
            Column(Modifier.weight(1f)) {
                Text(
                    hum.draft.title,
                    style = FloveTheme.type.body.copy(fontWeight = FontWeight.Bold),
                    color = c.text,
                )
                Text(
                    when (hum.problem) {
                        HumProblem.None -> stringResource(R.string.hum_sending, partner)
                        HumProblem.Limit -> stringResource(R.string.hum_pending_limit)
                        HumProblem.Failed -> stringResource(R.string.hum_pending_failed)
                    },
                    style = FloveTheme.type.small,
                    color = c.text2,
                )
            }
        }
        if (hum.problem != HumProblem.None) {
            Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
                FloveButton(
                    stringResource(R.string.hum_retry),
                    { actions.onRetry(hum.draft.id) },
                    variant = FloveButtonVariant.Tonal,
                    size = FloveButtonSize.Small,
                )
                FloveButton(
                    stringResource(R.string.hum_discard),
                    { actions.onDiscard(hum.draft.id) },
                    variant = FloveButtonVariant.Ghost,
                    size = FloveButtonSize.Small,
                )
            }
        }
    }
}
