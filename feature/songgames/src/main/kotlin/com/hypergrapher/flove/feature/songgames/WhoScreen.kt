package com.hypergrapher.flove.feature.songgames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.CoverStack
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.games.GameHero
import com.hypergrapher.flove.core.designsystem.games.GameStep
import com.hypergrapher.flove.core.designsystem.games.HeroMark
import com.hypergrapher.flove.core.designsystem.games.HeroPill
import com.hypergrapher.flove.core.designsystem.games.StepList
import com.hypergrapher.flove.core.model.music.WhoRound
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.songs.art

/** "Who sent it?": how it goes, what waits for me, and every round so far. */
@Composable
internal fun WhoRoute(
    routes: SongGameRoutes,
    viewModel: WhoViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    WhoContent(state, onStart = { viewModel.play(routes.onWhoRound) }, routes = routes)
}

@Composable
fun WhoContent(
    state: WhoUi,
    onStart: () -> Unit,
    routes: SongGameRoutes,
) = SongGameHome(
    routes.onBack,
    hero = { WhoHero(state.people.partner) },
    footer = { StartWho(state, onStart, routes.onAddSong) },
) {
    val partner = state.people.partner
    if (state.waiting.isNotEmpty()) {
        SectionHeader(stringResource(R.string.hum_waiting))
        state.waiting.forEachIndexed { i, round -> WhoRow(state, round, Modifier.cardIn(i), routes.onWhoRound) }
    }
    SectionHeader(stringResource(R.string.hum_how), Modifier.padding(top = FloveTheme.spacing.s3))
    StepList(
        listOf(
            GameStep(FloveIcons.Music, stringResource(R.string.who_step1), stringResource(R.string.who_step1_text)),
            GameStep(
                FloveIcons.Users,
                stringResource(R.string.who_step2),
                stringResource(R.string.who_step2_text, partner),
            ),
            GameStep(
                FloveIcons.Sparkles,
                stringResource(R.string.who_step3),
                stringResource(R.string.who_step3_text, partner),
            ),
        ),
        FloveTheme.colors.mint,
    )
    if (state.others.isNotEmpty()) {
        SectionHeader(stringResource(R.string.hum_rounds), Modifier.padding(top = FloveTheme.spacing.s3))
        state.others.forEach { WhoRow(state, it, Modifier, routes.onWhoRound) }
    }
}

@Composable
private fun WhoHero(partner: String) =
    GameHero(
        HeroMark(FloveTheme.colors.mint, null) { SceneArt(Scene.WhoSent, size = FloveTheme.sizes.sceneHero) },
        stringResource(R.string.who_eyebrow),
        stringResource(R.string.who_title),
        stringResource(R.string.who_line, partner),
        listOf(
            HeroPill(FloveIcons.Clock, stringResource(R.string.clip_pill_time)),
            HeroPill(FloveIcons.Music, stringResource(R.string.who_pill_songs)),
            HeroPill(FloveIcons.Users, stringResource(R.string.hum_pill_any)),
        ),
    )

/** Start, or how many songs are still missing. */
@Composable
private fun StartWho(
    state: WhoUi,
    onStart: () -> Unit,
    onAddSong: () -> Unit,
) {
    state.notice?.let { ProblemText(it.text(state.people.partner)) }
    val list = state.list
    if (list != null && !list.enough && state.waiting.isEmpty()) {
        Text(
            stringResource(R.string.who_not_enough, list.songs, list.needed),
            Modifier.fillMaxWidth(),
            style = FloveTheme.type.small,
            color = FloveTheme.colors.text2,
            textAlign = TextAlign.Center,
        )
        FloveButton(
            stringResource(R.string.who_add_song),
            onAddSong,
            Modifier.fillMaxWidth(),
            size = FloveButtonSize.Large,
            leadingIcon = FloveIcons.Plus,
        )
        return
    }
    FloveButton(
        stringResource(R.string.who_start),
        onStart,
        Modifier.fillMaxWidth(),
        size = FloveButtonSize.Large,
        leadingIcon = FloveIcons.Play,
        enabled = list != null,
        loading = state.starting,
    )
}

@Composable
internal fun WhoNotice.text(partner: String): String =
    when (this) {
        WhoNotice.Offline -> stringResource(R.string.guess_offline)
        WhoNotice.Failed -> stringResource(R.string.guess_failed)
        WhoNotice.Limit -> stringResource(R.string.who_limit, partner)
    }

/** One round: its five covers in a fan, and what it waits for or how it went. */
@Composable
private fun WhoRow(
    state: WhoUi,
    round: WhoRound,
    modifier: Modifier,
    onRound: (String) -> Unit,
) {
    val c = FloveTheme.colors
    val people = state.people
    val waits = round.waitsFor(people.myId)
    FloveCard(
        modifier.fillMaxWidth(),
        onClick = { onRound(round.id) },
        accent = c.mint,
        edge = waits,
        padding = FloveTheme.spacing.s3,
    ) {
        Row(
            Modifier.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            CoverStack(round.questions.map { it.card.art }, turned = waits)
            Column(Modifier.weight(1f)) {
                Text(
                    if (waits) {
                        stringResource(R.string.who_row_waits)
                    } else {
                        stringResource(R.string.who_row_you, round.people(people.myId))
                    },
                    style = FloveTheme.type.body.copy(fontWeight = FontWeight.Bold),
                    color = c.text,
                )
                Text(
                    when {
                        waits && !round.open(people.partnerId) -> {
                            stringResource(R.string.who_row_partner_played, people.partner)
                        }

                        waits -> {
                            stringResource(R.string.who_row_play)
                        }

                        round.open(people.partnerId) -> {
                            stringResource(R.string.who_row_open, people.partner)
                        }

                        else -> {
                            stringResource(R.string.who_row_partner, people.partner, round.people(people.partnerId))
                        }
                    },
                    style = FloveTheme.type.small,
                    color = if (waits) c.mint else c.text2,
                )
            }
            Icon(FloveIcons.ChevronRight, null, Modifier.size(FloveTheme.sizes.chevron), tint = c.text3)
        }
    }
}
