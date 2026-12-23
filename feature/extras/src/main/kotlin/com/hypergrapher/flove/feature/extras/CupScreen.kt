package com.hypergrapher.flove.feature.extras

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.common.getOrNull
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.games.FillingCup
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.NotedHeader
import com.hypergrapher.flove.core.designsystem.games.SegmentProgress
import com.hypergrapher.flove.core.designsystem.games.TopWay
import com.hypergrapher.flove.core.designsystem.games.WayRating
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.model.games.CupResult
import com.hypergrapher.flove.core.model.games.CupRules
import com.hypergrapher.flove.core.ui.games.GameFrame
import com.hypergrapher.flove.core.ui.games.dayText
import com.hypergrapher.flove.core.ui.games.partner
import java.time.ZoneId

internal class CupActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onRate: (String, Int) -> Unit = { _, _ -> },
    val onSave: () -> Unit = {},
    val onRetake: () -> Unit = {},
)

@Composable
internal fun CupRoute(
    routes: ExtrasRoutes,
    viewModel: CupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    WhileOnScreen(viewModel) { viewModel.whileOnScreen() }
    // while rating again, Back leads to the cups that are there
    val again = state.rating && state.cup.mine != null
    BackHandler(enabled = again) { viewModel.onCancel() }
    Box(Modifier.fillMaxSize()) {
        CupContent(
            state,
            CupActions(
                { if (again) viewModel.onCancel() else routes.onBack() },
                viewModel::onRetry,
                viewModel::onRate,
                viewModel::onSave,
                viewModel::onRetake,
            ),
        )
        ExtrasToast(state.notice, viewModel::onNoticeShown)
    }
}

@Composable
internal fun CupContent(
    state: CupUiState,
    actions: CupActions,
    modifier: Modifier = Modifier,
) {
    val mine = state.cup.mine
    AnimatedContent(
        if (state.ways == null) null else state.rating || mine == null,
        modifier.fillMaxSize().background(FloveTheme.colors.bg),
        transitionSpec = { fadeIn(tween(FloveMotion.MEDIUM)) togetherWith fadeOut(tween(FloveMotion.MEDIUM / 2)) },
        label = "cup",
    ) { rating ->
        when {
            rating == null -> {
                WithoutContent(
                    stringResource(R.string.cup_title),
                    state.failed,
                    actions.onRetry,
                    actions.onBack,
                )
            }

            rating || mine == null -> {
                RatePage(state, actions)
            }

            else -> {
                CupsPage(mine, state, actions)
            }
        }
    }
}

@Composable
private fun RatePage(
    state: CupUiState,
    actions: CupActions,
) {
    val ways = state.ways.orEmpty()
    val res = LocalResources.current
    GameFrame(
        stringResource(R.string.cup_title),
        stringResource(R.string.cup_subtitle),
        actions.onBack,
        footer = {
            FloveButton(
                stringResource(R.string.cup_save),
                actions.onSave,
                Modifier.fillMaxWidth(),
                enabled = state.complete,
                loading = state.busy,
            )
        },
        top = {
            SegmentProgress(
                state.rated - 1,
                ways.size,
                FloveTheme.colors.rose,
                stringResource(R.string.cup_cd_progress, state.rated, ways.size),
                Modifier.padding(horizontal = FloveTheme.spacing.screen),
            )
        },
    ) {
        KindNote(
            AnnotatedString(stringResource(R.string.cup_intro)),
            FloveIcons.Heart,
            tint = FloveTheme.colors.rose,
        )
        ways.forEachIndexed { i, way ->
            WayRating(
                optionIcon(way.icon),
                way.title,
                way.text,
                state.scores[way.key],
                { actions.onRate(way.key, it) },
                { res.getString(R.string.extras_cd_hearts, it, CupRules.MAX) },
                Modifier.cardIn(i),
            )
        }
    }
}

@Composable
private fun CupsPage(
    mine: CupResult,
    state: CupUiState,
    actions: CupActions,
) {
    val partner = state.people.partner
    val theirs = state.cup.partner
    GameFrame(
        stringResource(R.string.cup_title),
        stringResource(R.string.cup_subtitle_result, dayText(mine.at.atZone(ZoneId.systemDefault()).toLocalDate())),
        actions.onBack,
        footer = {
            FloveButton(
                stringResource(R.string.cup_retake),
                actions.onRetake,
                Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Tonal,
                leadingIcon = FloveIcons.RotateCw,
            )
        },
    ) {
        FloveCard(Modifier.cardIn(0).fillMaxWidth(), accent = FloveTheme.colors.rose, art = "cup") {
            Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
                Text(
                    stringResource(R.string.cup_result_title),
                    Modifier.semantics { heading() },
                    style = FloveTheme.type.gameTitle,
                    color = FloveTheme.colors.text,
                )
                Text(
                    stringResource(R.string.cup_result_text),
                    style = FloveTheme.type.small,
                    color = FloveTheme.colors.text2,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
                    CupColumn(mine, stringResource(R.string.extras_you), true, state, Modifier.weight(1f))
                    CupColumn(theirs, partner, false, state, Modifier.weight(1f))
                }
            }
        }
        if (theirs == null) {
            KindNote(AnnotatedString(stringResource(R.string.cup_waiting, partner)), FloveIcons.Lock)
        } else {
            Together(mine, theirs, state)
        }
        Earlier(state)
    }
}

@Composable
private fun CupColumn(
    result: CupResult?,
    name: String,
    mine: Boolean,
    state: CupUiState,
    modifier: Modifier,
) = Column(
    modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
) {
    val top = result?.top3.orEmpty().mapNotNull { state.way(it)?.title }
    FillingCup(
        result?.let(CupRules::fill) ?: 0f,
        mine,
        if (top.isEmpty()) name else stringResource(R.string.cup_cd_cup, name, top.joinToString()),
        size = FloveTheme.sizes.sceneCard,
    )
    Text(name, style = FloveTheme.type.label, color = FloveTheme.colors.text, maxLines = 1)
    top.forEachIndexed { i, title -> TopWay(i + 1, title, mine) }
    if (result != null && top.isEmpty()) {
        Text(
            stringResource(R.string.cup_none),
            style = FloveTheme.type.caption,
            color = FloveTheme.colors.text2,
            textAlign = TextAlign.Center,
        )
    }
}

/** What we have in common, then small things to do from what fills the other's cup. Never homework. */
@Composable
private fun Together(
    mine: CupResult,
    theirs: CupResult,
    state: CupUiState,
) {
    val partner = state.people.partner
    val shared = CupRules.shared(mine, theirs).firstNotNullOfOrNull { state.way(it) }
    KindNote(
        buildAnnotatedString {
            if (shared == null) {
                append(stringResource(R.string.cup_different))
            } else {
                withStyle(SpanStyle(FloveTheme.colors.text, fontWeight = FloveTheme.type.label.fontWeight)) {
                    append(stringResource(R.string.cup_shared, shared.title))
                }
                append("\n")
                append(shared.fromAfar.named(partner))
            }
        },
        FloveIcons.HeartHandshake,
    )
    val ways = theirs.top3.mapNotNull { state.way(it) }
    if (ways.isEmpty()) return
    NotedHeader(
        stringResource(R.string.cup_ideas, partner),
        stringResource(R.string.cup_ideas_note),
        Modifier.padding(top = FloveTheme.spacing.s3),
    )
    ListGroup {
        ways.forEachIndexed { i, way ->
            // another idea each month, so the list does not go stale between two snapshots
            val month = state.people.today?.monthValue ?: 0
            val idea = way.ideas.getOrNull(month % way.ideas.size.coerceAtLeast(1)) ?: return@forEachIndexed
            ListRow(
                idea.named(partner),
                icon = optionIcon(way.icon),
                subtitle = way.title,
                divider = i < ways.lastIndex,
            )
        }
    }
}

@Composable
private fun Earlier(state: CupUiState) {
    val before = state.cup.earlier.firstOrNull { it.top3.isNotEmpty() }
    val way = before?.top3?.firstOrNull()?.let { state.way(it) }
    Text(
        if (before != null && way != null) {
            stringResource(
                R.string.cup_earlier,
                dayText(before.at.atZone(ZoneId.systemDefault()).toLocalDate(), "LLLL"),
                way.title,
            )
        } else {
            stringResource(R.string.cup_on_us)
        },
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s2),
        style = FloveTheme.type.small,
        color = FloveTheme.colors.text3,
        textAlign = TextAlign.Center,
    )
}
