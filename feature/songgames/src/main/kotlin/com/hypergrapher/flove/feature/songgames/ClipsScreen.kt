package com.hypergrapher.flove.feature.songgames

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.games.GameHero
import com.hypergrapher.flove.core.designsystem.games.GameStep
import com.hypergrapher.flove.core.designsystem.games.HeroMark
import com.hypergrapher.flove.core.designsystem.games.HeroPill
import com.hypergrapher.flove.core.designsystem.games.StepList
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.ui.games.partner
import kotlinx.coroutines.flow.onStart

/** Guess the song: how a round goes, what waits for me, and every round so far (mockup `guess`). */
@Composable
internal fun ClipsRoute(
    routes: SongGameRoutes,
    viewModel: HumViewModel = hiltViewModel(),
) {
    val state by viewModel.clips.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    ClipsContent(state, routes)
}

@Composable
fun ClipsContent(
    state: HumUi,
    routes: SongGameRoutes,
) = SongGameHome(
    routes.onBack,
    hero = { ClipsHero(state.people.partner) },
    footer = {
        FloveButton(
            stringResource(R.string.clip_start),
            routes.onClip,
            Modifier.fillMaxWidth(),
            size = FloveButtonSize.Large,
            leadingIcon = FloveIcons.Music,
        )
    },
) {
    WaitingRounds(state.people, state.waiting, routes.onRound)
    val partner = state.people.partner
    SectionHeader(stringResource(R.string.hum_how), Modifier.padding(top = FloveTheme.spacing.s3))
    StepList(
        listOf(
            GameStep(
                FloveIcons.Scissors,
                stringResource(R.string.clip_step1),
                stringResource(R.string.clip_step1_text),
            ),
            GameStep(
                FloveIcons.Ear,
                stringResource(R.string.clip_step2, partner),
                stringResource(R.string.clip_step2_text, partner),
            ),
            GameStep(
                FloveIcons.PartyPopper,
                stringResource(R.string.clip_step3),
                stringResource(R.string.clip_step3_text),
            ),
        ),
        ActivityType.Music.color,
    )
    PastRounds(state.people, state.others, routes.onRound)
    if (state.offline) OfflineLine()
}

@Composable
private fun ClipsHero(partner: String) =
    GameHero(
        HeroMark(ActivityType.Music.color, null) { SceneArt(Scene.Record, size = FloveTheme.sizes.sceneHero) },
        stringResource(R.string.clip_eyebrow),
        stringResource(R.string.clip_title),
        stringResource(R.string.clip_line, partner),
        listOf(
            HeroPill(FloveIcons.Clock, stringResource(R.string.clip_pill_time)),
            HeroPill(FloveIcons.Headphones, stringResource(R.string.clip_pill_spotify)),
            HeroPill(FloveIcons.Users, stringResource(R.string.hum_pill_any)),
        ),
    )
