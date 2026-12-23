package com.hypergrapher.flove.feature.extras

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SkeletonBox
import com.hypergrapher.flove.core.designsystem.games.Consent
import com.hypergrapher.flove.core.designsystem.games.IdeaLook
import com.hypergrapher.flove.core.designsystem.games.IdeaSwiper
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.MatchMoment
import com.hypergrapher.flove.core.designsystem.games.MatchRow
import com.hypergrapher.flove.core.designsystem.games.NotedHeader
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.model.games.DateIdea
import com.hypergrapher.flove.core.model.games.DateIdeas
import com.hypergrapher.flove.core.model.games.WishState
import com.hypergrapher.flove.core.ui.games.GameFrame
import com.hypergrapher.flove.core.ui.games.WishActions
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.R as UiR

internal class DateIdeasActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onTag: (String?) -> Unit = {},
    val onVote: (Consent) -> Unit = {},
    val onShowMatches: (Boolean) -> Unit = {},
    val onMatchSeen: () -> Unit = {},
    val onPlan: (DateIdea) -> Unit = {},
    val onAdd: (DateIdea) -> Unit = {},
    val onPremium: () -> Unit = {},
)

@Composable
internal fun DateIdeasRoute(
    matches: Boolean,
    routes: ExtrasRoutes,
) {
    val viewModel = hiltViewModel<DateIdeasViewModel, DateIdeasViewModel.Factory> { it.create(matches) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    WhileOnScreen(viewModel) { viewModel.whileOnScreen() }
    BackHandler(enabled = state.match != null || (state.showMatches && !matches)) {
        if (state.match != null) viewModel.onMatchSeen() else viewModel.onShowMatches(false)
    }
    Box(Modifier.fillMaxSize()) {
        DateIdeasContent(
            state,
            DateIdeasActions(
                routes.onBack,
                viewModel::onRetry,
                viewModel::onTag,
                { viewModel.onVote(it.key) },
                viewModel::onShowMatches,
                viewModel::onMatchSeen,
                { idea ->
                    viewModel.onMatchSeen()
                    routes.onPlan(idea.title, idea.text)
                },
                viewModel::onAdd,
                routes.onPremium,
            ),
        )
        ExtrasToast(state.notice, viewModel::onNoticeShown)
    }
}

@Composable
internal fun DateIdeasContent(
    state: DateIdeasUiState,
    actions: DateIdeasActions,
    modifier: Modifier = Modifier,
    frame: Float? = null,
) {
    val c = FloveTheme.colors
    Box(modifier.fillMaxSize().background(c.bg)) {
        GameFrame(
            stringResource(R.string.dates_title),
            stringResource(R.string.dates_subtitle),
            actions.onBack,
            top = {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(
                            rememberScrollState(),
                        ).padding(horizontal = FloveTheme.spacing.screen),
                    horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
                ) {
                    FloveChip(
                        stringResource(R.string.dates_matches),
                        state.showMatches,
                        { actions.onShowMatches(!state.showMatches) },
                        count = state.matches.size,
                        icon = FloveIcons.Heart,
                    )
                    if (!state.showMatches) {
                        TAGS.forEach { (tag, label) ->
                            FloveChip(
                                stringResource(label),
                                state.tag == tag,
                                { actions.onTag(if (state.tag == tag) null else tag) },
                            )
                        }
                    }
                }
            },
            centered = !state.showMatches,
        ) {
            if (state.showMatches) Matches(state, actions) else Deck(state, actions)
        }
        state.match?.let { MatchOverlay(it, state, actions, frame) }
    }
}

@Composable
private fun Deck(
    state: DateIdeasUiState,
    actions: DateIdeasActions,
) {
    val deck = state.deck
    val idea = state.top
    when {
        state.failed -> {
            EmptyState(
                stringResource(R.string.extras_failed),
                stringResource(R.string.extras_failed_text),
                image = { SceneArt(Scene.Cloud, size = FloveTheme.sizes.sceneEmpty) },
                action = { FloveButton(stringResource(UiR.string.game_retry), actions.onRetry) },
            )
        }

        deck == null -> {
            SkeletonBox(Modifier.fillMaxWidth().height(FloveTheme.sizes.onThisDayHeight * 2))
        }

        idea == null -> {
            AllDone(deck, state, actions)
        }

        else -> {
            IdeaSwiper(
                look(idea),
                actions.onVote,
                { stringResource(it.labelRes) },
                enterKey = idea.id,
                more = deck.ideas.size > 1,
            )
            KindNote(AnnotatedString(stringResource(R.string.dates_private)), FloveIcons.Lock)
        }
    }
}

@Composable
private fun AllDone(
    deck: DateIdeas,
    state: DateIdeasUiState,
    actions: DateIdeasActions,
) = Column(
    Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
) {
    SceneArt(Scene.Picnic, size = FloveTheme.sizes.sceneEmpty)
    Headline(
        stringResource(if (state.tag == null) R.string.dates_done else R.string.dates_done_tag),
        stringResource(if (state.tag == null) R.string.dates_done_text else R.string.dates_done_tag_text),
    )
    if (state.tag != null) {
        FloveButton(stringResource(R.string.dates_all), { actions.onTag(null) }, variant = FloveButtonVariant.Tonal)
    } else if (state.matches.isNotEmpty()) {
        FloveButton(
            stringResource(R.string.dates_see_matches),
            { actions.onShowMatches(true) },
            variant = FloveButtonVariant.Soft,
            leadingIcon = FloveIcons.Heart,
        )
    }
    if (deck.locked > 0) {
        FloveButton(
            stringResource(R.string.dates_premium, deck.locked),
            actions.onPremium,
            variant = FloveButtonVariant.Premium,
            leadingIcon = FloveIcons.Crown,
        )
    }
}

@Composable
private fun Matches(
    state: DateIdeasUiState,
    actions: DateIdeasActions,
) {
    if (state.matches.isEmpty()) {
        EmptyState(
            stringResource(R.string.dates_no_matches),
            stringResource(R.string.dates_no_matches_text),
            image = { SceneArt(Scene.Picnic, size = FloveTheme.sizes.sceneEmpty) },
            action = { FloveButton(stringResource(R.string.dates_swipe), { actions.onShowMatches(false) }) },
        )
        return
    }
    NotedHeader(stringResource(R.string.dates_matches_title), stringResource(R.string.dates_matches_note))
    state.matches.forEachIndexed { i, idea ->
        MatchRow(look(idea), idea.text, index = i) {
            WishActions(state.wish(idea), { actions.onPlan(idea) }, { actions.onAdd(idea) })
        }
    }
}

@Composable
private fun MatchOverlay(
    idea: DateIdea,
    state: DateIdeasUiState,
    actions: DateIdeasActions,
    frame: Float?,
) = MatchMoment(
    stringResource(R.string.dates_match),
    stringResource(R.string.dates_match_text, idea.title),
    state.people.faces,
    Modifier.fillMaxSize(),
    frame,
) {
    FloveButton(
        stringResource(UiR.string.wish_plan),
        { actions.onPlan(idea) },
        Modifier.fillMaxWidth(),
        leadingIcon = FloveIcons.CalendarPlus,
    )
    if (state.wish(idea) == WishState.Open) {
        FloveButton(
            stringResource(UiR.string.wish_add),
            { actions.onAdd(idea) },
            Modifier.fillMaxWidth(),
            variant = FloveButtonVariant.Tonal,
            leadingIcon = FloveIcons.ListChecks,
        )
    }
    FloveButton(
        stringResource(R.string.dates_keep),
        actions.onMatchSeen,
        Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Ghost,
    )
}

/** How an idea looks: its sky comes from its place in the list, so it is the same on both phones. */
@Composable
private fun look(idea: DateIdea): IdeaLook =
    IdeaLook(
        idea.title,
        idea.text,
        optionIcon(idea.icon),
        listOfNotNull(
            stringResource(
                when {
                    DateIdea.TAG_TOGETHER !in idea.tags -> R.string.dates_tag_apart
                    DateIdea.TAG_APART !in idea.tags -> R.string.dates_tag_together
                    else -> R.string.dates_tag_both
                },
            ),
            stringResource(R.string.dates_tag_free).takeIf { DateIdea.TAG_FREE in idea.tags },
            stringResource(R.string.dates_tag_home).takeIf { DateIdea.TAG_HOME in idea.tags },
            idea.duration.takeIf { it.isNotBlank() },
        ),
        idea.sort,
    )

private val Consent.labelRes: Int
    get() =
        when (this) {
            Consent.Yes -> R.string.dates_yes
            Consent.Maybe -> R.string.dates_maybe
            Consent.No -> R.string.dates_no
        }

private val TAGS =
    listOf(
        DateIdea.TAG_APART to R.string.dates_f_apart,
        DateIdea.TAG_TOGETHER to R.string.dates_f_together,
        DateIdea.TAG_FREE to R.string.dates_tag_free,
        DateIdea.TAG_HOME to R.string.dates_tag_home,
    )
