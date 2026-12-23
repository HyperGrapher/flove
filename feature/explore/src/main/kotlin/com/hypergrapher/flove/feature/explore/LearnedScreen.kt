package com.hypergrapher.flove.feature.explore

import androidx.annotation.StringRes
import androidx.compose.foundation.background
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SkeletonBox
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.LaterCard
import com.hypergrapher.flove.core.designsystem.games.LearnedCard
import com.hypergrapher.flove.core.designsystem.games.LoveMapCard
import com.hypergrapher.flove.core.designsystem.games.LoveMapChart
import com.hypergrapher.flove.core.designsystem.games.LoveMapPetal
import com.hypergrapher.flove.core.designsystem.games.ResultHeading
import com.hypergrapher.flove.core.designsystem.games.SharedChip
import com.hypergrapher.flove.core.designsystem.games.SharedWish
import com.hypergrapher.flove.core.designsystem.games.color
import com.hypergrapher.flove.core.designsystem.games.icon
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.model.games.BucketItem
import com.hypergrapher.flove.core.model.games.BucketRules
import com.hypergrapher.flove.core.model.games.BucketWish
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.LearnedSummary
import com.hypergrapher.flove.core.model.games.LearnedThing
import com.hypergrapher.flove.core.model.games.LoveMapRules
import com.hypergrapher.flove.core.model.games.MapPetal
import com.hypergrapher.flove.core.model.games.SharedWishItem
import com.hypergrapher.flove.core.model.games.Strength
import com.hypergrapher.flove.core.model.withPartner
import com.hypergrapher.flove.core.ui.games.ExperimentActions
import com.hypergrapher.flove.core.ui.games.ExperimentPanel
import com.hypergrapher.flove.core.ui.games.WishActions
import com.hypergrapher.flove.core.ui.games.WishSheet
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.games.promptAreaRes
import com.hypergrapher.flove.core.ui.R as UiR

@Composable
internal fun LearnedRoute(
    routes: ExploreRoutes,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LearnedViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.whileOnScreen() }
    }
    Box(modifier.fillMaxSize()) {
        LearnedContent(
            state,
            routes,
            ExperimentActions(viewModel::onStatus, { viewModel.onChoose(true) }, state.busy),
            viewModel::onRetry,
            onBack,
            onBucket = viewModel::onBucket,
        )
        val experiment = state.learned?.experiment
        if (state.choosing && experiment != null) {
            FloveBottomSheet({ viewModel.onChoose(false) }) {
                WishSheet(experiment.wishes, state.people, state.busy, viewModel::onPick)
            }
        }
        NoticeToast(state.notice, viewModel::onNoticeShown)
    }
}

/** The long view over all our rounds. It never says who knows whom better. */
@Composable
internal fun LearnedContent(
    state: LearnedUiState,
    routes: ExploreRoutes,
    experiment: ExperimentActions,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onBucket: (BucketWish) -> Unit = {},
) {
    val scroll = rememberScrollState()
    val learned = state.learned
    val rounds = learned?.story?.rounds ?: 0
    Column(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        FloveTopBar(
            stringResource(R.string.learned_title),
            subtitle =
                if (rounds > 0) {
                    pluralStringResource(R.plurals.learned_from, rounds, rounds)
                } else {
                    stringResource(R.string.learned_from_none)
                },
            scrolled = scroll.value > 0,
            onBack = onBack,
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .navigationBarsPadding()
                .padding(horizontal = FloveTheme.spacing.screen)
                .padding(top = FloveTheme.spacing.s2, bottom = FloveTheme.spacing.s8),
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s6),
        ) {
            when {
                learned != null -> {
                    Loaded(learned, state, routes, experiment, onBucket)
                }

                state.failed -> {
                    EmptyState(
                        stringResource(R.string.learned_failed),
                        stringResource(R.string.explore_loading_failed_text),
                        image = { SceneArt(Scene.Cloud, size = FloveTheme.sizes.sceneEmpty) },
                        action = { FloveButton(stringResource(R.string.explore_retry), onRetry) },
                    )
                }

                else -> {
                    SkeletonBox(Modifier.fillMaxWidth().height(FloveTheme.sizes.onThisDayHeight * 2))
                    SkeletonBox(Modifier.fillMaxWidth().height(FloveTheme.sizes.onThisDayHeight))
                }
            }
        }
    }
}

@Composable
private fun Loaded(
    learned: LearnedSummary,
    state: LearnedUiState,
    routes: ExploreRoutes,
    actions: ExperimentActions,
    onBucket: (BucketWish) -> Unit,
) {
    val people = state.people
    LoveMap(learned)
    learned.experiment?.let {
        Part(FloveIcons.FlaskConical, R.string.learned_experiment, GameType.GrowTogether.color, null) {
            ExperimentPanel(it, people, actions)
        }
    }
    if (learned.premium) {
        Things(learned.learned.orEmpty(), learned.story.learned, people, routes)
        Strengths(learned.strengths.orEmpty())
        Wishes(learned.wishes.orEmpty(), state, routes, onBucket)
    } else {
        Kept(learned, routes)
    }
    LaterCard(
        stringResource(R.string.learned_later),
        stringResource(R.string.learned_later_text),
        FloveIcons.Brain,
        stringResource(R.string.learned_later_badge),
    )
}

@Composable
private fun LoveMap(learned: LearnedSummary) {
    val petals = LoveMapRules.petals(learned.areas)
    val best = LoveMapRules.best(learned.areas).mapNotNull { promptAreaRes(it) }.map { stringResource(it) }
    val filled = petals.count { it.known.explored > 0 }
    LoveMapCard(
        stringResource(R.string.learned_map),
        when (best.size) {
            0 -> stringResource(R.string.learned_map_start)
            1 -> stringResource(R.string.learned_map_best, best[0])
            else -> stringResource(R.string.learned_map_best_two, best[0], best[1])
        },
        stringResource(R.string.learned_map_explored),
        stringResource(R.string.learned_map_sync),
    ) {
        LoveMapChart(
            petals.map {
                val name = promptAreaRes(it.area)?.let { id -> stringResource(id) }.orEmpty()
                LoveMapPetal(name, it.explored, it.inSync, petalWords(name, it))
            },
            stringResource(R.string.learned_map_cd, filled, petals.size),
            stringResource(R.string.learned_map_hint),
        )
    }
}

/** "Support: 6 cards explored, 7 of 8 guesses in sync". */
@Composable
private fun petalWords(
    name: String,
    petal: MapPetal,
): String {
    val known = petal.known
    val explored = pluralStringResource(R.plurals.learned_petal, known.explored, known.explored)
    val sync = if (known.total > 0) stringResource(R.string.learned_petal_sync, known.same, known.total) else null
    val numbers = listOfNotNull(explored, sync).joinToString(" · ")
    return stringResource(R.string.learned_petal_detail, name, numbers)
}

@Composable
private fun Part(
    icon: ImageVector,
    @StringRes title: Int,
    tint: Color,
    @StringRes note: Int?,
    count: Int? = null,
    content: @Composable ColumnScope.() -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
    ResultHeading(icon, stringResource(title), tint, note = note?.let { stringResource(it) }, count = count)
    content()
}

/** Every answer one of us had not guessed, two to a row. */
@Composable
private fun Things(
    things: List<LearnedThing>,
    total: Int,
    people: GamePeople,
    routes: ExploreRoutes,
) {
    val violet = FloveTheme.colors.violet2
    Part(FloveIcons.Sparkles, R.string.learned_things, violet, R.string.learned_things_note, total) {
        if (things.isEmpty()) {
            KindNote(AnnotatedString(stringResource(R.string.learned_things_none)), FloveIcons.Sparkles, tint = violet)
        }
        var all by rememberSaveable { mutableStateOf(false) }
        val shown = if (all) things else things.take(WALL)
        shown.chunked(2).forEachIndexed { row, pair ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
            ) {
                pair.forEachIndexed { i, thing ->
                    Thing(thing, people, row * 2 + i, Modifier.weight(1f).fillMaxHeight()) {
                        routes.onRound(thing.roundId)
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
        if (shown.size < things.size) {
            FloveButton(
                stringResource(R.string.learned_things_all),
                { all = true },
                Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Tonal,
            )
        }
    }
}

private const val WALL = 6

@Composable
private fun Thing(
    thing: LearnedThing,
    people: GamePeople,
    index: Int,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val mine = thing.about == people.myId
    val body = thing.body
    val hearts = thing.value.n
    val option = body.options.firstOrNull { it.key == thing.value.option }
    LearnedCard(
        if (mine) {
            stringResource(
                R.string.learned_about_you,
            )
        } else {
            stringResource(R.string.learned_about, people.partner)
        },
        option?.label ?: hearts?.let { stringResource(R.string.learned_hearts, it) }.orEmpty(),
        modifier,
        index,
        if (mine) FloveTheme.colors.violet2 else FloveTheme.colors.rose,
        option?.let { optionIcon(it.icon) } ?: FloveIcons.Heart,
        onClick,
        note = if (mine) body.self else body.guess?.withPartner(people.partner) ?: body.self,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Strengths(strengths: List<Strength>) {
    if (strengths.isEmpty()) return
    val mint = FloveTheme.colors.mint
    Part(FloveIcons.HeartHandshake, R.string.learned_strengths, mint, R.string.learned_strengths_note) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        ) {
            strengths.forEachIndexed { i, one -> SharedChip(one.title, optionIcon(one.icon), accent = mint, index = i) }
        }
    }
}

@Composable
private fun Wishes(
    wishes: List<SharedWishItem>,
    state: LearnedUiState,
    routes: ExploreRoutes,
    onBucket: (BucketWish) -> Unit,
) {
    if (wishes.isEmpty()) return
    val color = GameType.WishList.color
    Part(FloveIcons.Heart, R.string.learned_wishes, color, R.string.learned_wishes_note, wishes.size) {
        wishes.forEachIndexed { i, wish ->
            SharedWish(
                wish.title,
                optionIcon(wish.icon),
                state.people.faces,
                color,
                index = i,
                note = promptAreaRes(wish.area)?.let { stringResource(it) },
            ) {
                val bucket = BucketWish(wish.title, BucketItem.WISH_LIST, wish.key)
                WishActions(
                    BucketRules.wishState(state.extras, bucket),
                    { routes.onPlan(wish.title) },
                    { onBucket(bucket) },
                )
            }
        }
    }
}

/** What a free couple has collected: the counts, and that Premium opens the lists. */
@Composable
private fun Kept(
    learned: LearnedSummary,
    routes: ExploreRoutes,
) {
    val things = learned.story.learned
    val wishes = learned.story.wishes
    val strengths = learned.strengthCount
    ListGroup {
        ListRow(
            pluralStringResource(R.plurals.learned_count_things, things, things),
            icon = FloveIcons.Sparkles,
            subtitle = stringResource(R.string.learned_things_note),
        )
        ListRow(
            pluralStringResource(R.plurals.learned_count_strengths, strengths, strengths),
            icon = FloveIcons.HeartHandshake,
            subtitle = stringResource(R.string.learned_strengths_note),
        )
        ListRow(
            pluralStringResource(R.plurals.learned_count_wishes, wishes, wishes),
            icon = FloveIcons.Heart,
            subtitle = stringResource(R.string.learned_wishes_note),
            divider = false,
        )
    }
    KindNote(
        AnnotatedString(stringResource(R.string.learned_kept)),
        FloveIcons.Crown,
        tint = FloveTheme.colors.peach,
    )
    FloveButton(
        stringResource(UiR.string.game_premium_see),
        routes.onPremium,
        Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Premium,
        leadingIcon = FloveIcons.Crown,
    )
}
