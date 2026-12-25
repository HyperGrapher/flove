package com.hypergrapher.flove.feature.songgames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.data.PendingHum
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.games.GameHero
import com.hypergrapher.flove.core.designsystem.games.GameStep
import com.hypergrapher.flove.core.designsystem.games.HeroMark
import com.hypergrapher.flove.core.designsystem.games.HeroPill
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.StepList
import com.hypergrapher.flove.core.model.music.HumProblem
import com.hypergrapher.flove.core.ui.games.dayText
import com.hypergrapher.flove.core.ui.games.partner
import kotlinx.coroutines.flow.onStart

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
    SongGameHome(
        actions.onBack,
        modifier,
        hero = { HumHero() },
        footer = {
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
        },
    ) {
        WhatWaits(state, actions)
        HowItGoes(state.people.partner)
        PastRounds(state.people, state.others, actions.onRound)
        if (state.offline) OfflineLine()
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
    WaitingRounds(state.people, state.waiting, actions.onRound)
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
