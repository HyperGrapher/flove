package com.hypergrapher.flove.feature.explore

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.hypergrapher.flove.core.data.PartnerPlace
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.games.DeckCard
import com.hypergrapher.flove.core.designsystem.games.GameTypeCard
import com.hypergrapher.flove.core.designsystem.games.GameTypeCardWidth
import com.hypergrapher.flove.core.designsystem.games.InPlayCard
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.MoveHero
import com.hypergrapher.flove.core.designsystem.games.NotedHeader
import com.hypergrapher.flove.core.designsystem.games.PickHero
import com.hypergrapher.flove.core.designsystem.games.PickOption
import com.hypergrapher.flove.core.designsystem.games.PresenceStrip
import com.hypergrapher.flove.core.designsystem.games.RoundRow
import com.hypergrapher.flove.core.designsystem.games.StoryCard
import com.hypergrapher.flove.core.designsystem.games.StoryNumber
import com.hypergrapher.flove.core.model.games.ExploreRules
import com.hypergrapher.flove.core.model.games.ExploreState
import com.hypergrapher.flove.core.model.games.GameMood
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.YourMove
import com.hypergrapher.flove.core.ui.games.areaRes
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.labelRes
import com.hypergrapher.flove.core.ui.games.lineRes
import com.hypergrapher.flove.core.ui.games.nameRes
import com.hypergrapher.flove.core.ui.games.partner
import kotlinx.coroutines.flow.onStart
import java.time.ZoneId
import java.time.format.TextStyle
import kotlin.collections.List
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import com.hypergrapher.flove.core.ui.R as UiR

@Composable
internal fun PartnerHere(
    place: PartnerPlace,
    explore: ExploreState,
    state: ExploreUiState,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val partner = state.people.partner
    val inRound = place.roundId != null
    val joinable = explore.open.any { it.id == place.roundId }
    val time =
        remember(state.now, state.people, configuration) {
            partnerTime(context, state.people, partner, state.now, ZoneId.systemDefault())
        }
    val here = stringResource(if (inRound) R.string.explore_here_round else R.string.explore_here, partner)
    PresenceStrip(
        buildAnnotatedString {
            withStyle(SpanStyle(FloveTheme.colors.text, fontWeight = FloveTheme.type.label.fontWeight)) { append(here) }
            time?.let { append("\n$it") }
        },
        stringResource(if (joinable) R.string.explore_join else R.string.explore_play_live),
        onPlay.takeIf { joinable || ExploreRules.liveDeck(explore) != null },
        modifier,
    )
}

@Composable
internal fun YourMoveCard(
    explore: ExploreState,
    state: ExploreUiState,
    routes: ExploreRoutes,
    actions: ExploreActions,
    modifier: Modifier = Modifier,
) {
    val partner = state.people.partner
    when (val move = ExploreRules.yourMove(explore)) {
        is YourMove.Reveal -> {
            // Wish List and the check-up never flip or open anything (H1)
            val shared = move.round.sharedOnly
            MoveHero(
                stringResource(if (shared) R.string.explore_move_shared else R.string.explore_move_reveal),
                stringResource(
                    if (shared) R.string.explore_move_shared_title else R.string.explore_move_reveal_title,
                    move.round.title,
                ),
                stringResource(if (shared) R.string.explore_move_shared_text else R.string.explore_move_reveal_text),
                stringResource(
                    if (shared) R.string.explore_move_shared_button else R.string.explore_move_reveal_button,
                ),
                state.people.faces,
                { routes.onRound(move.round.id) },
                modifier,
                seal = FloveIcons.Heart,
            )
        }

        is YourMove.Turn -> {
            val round = move.round
            val waiting = round.partnerFinishedAt != null
            MoveHero(
                stringResource(R.string.explore_move_turn),
                if (waiting) {
                    stringResource(R.string.explore_move_turn_waiting, partner, round.title)
                } else {
                    stringResource(R.string.explore_move_turn_open, round.title)
                },
                if (waiting) {
                    stringResource(
                        if (round.sharedOnly) {
                            R.string.explore_move_turn_shared_text
                        } else {
                            R.string.explore_move_turn_waiting_text
                        },
                    )
                } else {
                    stringResource(R.string.explore_move_turn_open_text, round.myDone, round.size)
                },
                stringResource(R.string.explore_move_turn_button),
                state.people.faces,
                { routes.onRound(round.id) },
                modifier,
            )
        }

        is YourMove.Pick -> {
            val decks = listOfNotNull(move.quick, move.deep)
            if (decks.isEmpty()) return
            PickHero(
                stringResource(R.string.explore_pick),
                stringResource(R.string.explore_pick_title),
                decks.mapNotNull { deck ->
                    val type = deck.type ?: return@mapNotNull null
                    PickOption(
                        deck.key,
                        type,
                        stringResource(
                            if (deck ==
                                move.deep
                            ) {
                                R.string.explore_pick_deep
                            } else {
                                R.string.explore_pick_quick
                            },
                        ),
                        deck.title,
                        stringResource(R.string.explore_minutes, ExploreRules.minutes(type)),
                    )
                },
                { key -> decks.firstOrNull { it.key == key }?.let(actions.onStart) },
                modifier,
            )
        }
    }
}

@Composable
internal fun InPlayRail(
    explore: ExploreState,
    people: GamePeople,
    routes: ExploreRoutes,
) {
    if (explore.open.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        NotedHeader(
            stringResource(R.string.explore_in_play),
            stringResource(R.string.explore_in_play_note),
            Modifier.padding(horizontal = FloveTheme.spacing.screen),
        )
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = FloveTheme.spacing.screen)
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            explore.open.forEachIndexed { i, round ->
                val type = round.type ?: return@forEachIndexed
                val (strong, rest) = statusLine(round, people)
                InPlayCard(
                    type,
                    round.title,
                    buildAnnotatedString {
                        strong?.let {
                            withStyle(
                                SpanStyle(FloveTheme.colors.roseText, fontWeight = FloveTheme.type.label.fontWeight),
                            ) { append(it) }
                        }
                        append(rest)
                    },
                    round.myDone.toFloat() / round.size.coerceAtLeast(1),
                    round.partnerDone.toFloat() / round.size.coerceAtLeast(1),
                    stringResource(
                        R.string.explore_cd_progress,
                        round.myDone,
                        round.partnerDone,
                        round.size,
                        people.partner,
                    ),
                    round.myTurn,
                    { routes.onRound(round.id) },
                    Modifier.cardIn(i).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
internal fun TypesSection(
    explore: ExploreState,
    routes: ExploreRoutes,
) {
    val types = remember(explore.types) { explore.types.mapNotNull { GameType.fromKey(it.key) } }
    var mood by rememberSaveable { mutableStateOf<GameMood?>(null) }
    val scroll = rememberScrollState()
    val inset = FloveTheme.spacing.screen
    val step = with(LocalDensity.current) { (GameTypeCardWidth + FloveTheme.spacing.s3).toPx() }
    LaunchedEffect(mood) {
        val first = types.indexOfFirst { mood == null || mood in ExploreRules.moods(it) }
        if (first >= 0) scroll.animateScrollTo((first * step).roundToInt())
    }
    Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        NotedHeader(stringResource(R.string.explore_types), null, Modifier.padding(horizontal = inset))
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = inset),
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        ) {
            FloveChip(stringResource(UiR.string.game_mood_all), mood == null, { mood = null })
            ExploreRules.moodChips(types).forEach { m ->
                FloveChip(stringResource(m.labelRes), mood == m, { mood = if (mood == m) null else m }, icon = m.icon)
            }
        }
        Row(
            Modifier
                .horizontalScroll(
                    scroll,
                    flingBehavior = rememberSnapFlingBehavior(remember(scroll, step) { StepSnap(scroll, step) }),
                ).padding(horizontal = inset)
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            types.forEach { type ->
                val decks = explore.decks.filter { it.typeKey == type.key }
                GameTypeCard(
                    type,
                    stringResource(type.areaRes),
                    stringResource(type.nameRes),
                    stringResource(type.lineRes),
                    stringResource(UiR.string.game_depth_scale_light),
                    stringResource(UiR.string.game_depth_scale_deep),
                    stringResource(
                        R.string.explore_type_decks_free,
                        pluralStringResource(R.plurals.explore_type_decks, decks.size, decks.size),
                        decks.count { !it.premium },
                    ),
                    stringResource(R.string.explore_minutes, ExploreRules.minutes(type)),
                    { routes.onType(type) },
                    Modifier.fillMaxHeight(),
                    dimmed = mood != null && mood !in ExploreRules.moods(type),
                )
            }
        }
    }
}

/** Lets a rail of equal cards come to rest with a card at its start. */
private class StepSnap(
    private val scroll: ScrollState,
    private val step: Float,
) : SnapLayoutInfoProvider {
    override fun calculateSnapOffset(velocity: Float): Float {
        val at = scroll.value / step
        val target =
            when {
                velocity > 0 -> ceil(at)
                velocity < 0 -> floor(at)
                else -> at.roundToInt().toFloat()
            }
        return target * step - scroll.value
    }
}

private val GameMood.icon
    get() =
        when (this) {
            GameMood.Laugh -> FloveIcons.Laugh
            GameMood.Learn -> FloveIcons.Brain
            GameMood.Deep -> FloveIcons.MoonStar
            GameMood.Plan -> FloveIcons.Map
            GameMood.Closer -> FloveIcons.Heart
        }

@Composable
internal fun DecksSection(
    explore: ExploreState,
    actions: ExploreActions,
    modifier: Modifier = Modifier,
) {
    val decks = remember(explore) { ExploreRules.gridDecks(explore) }
    if (decks.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        NotedHeader(stringResource(R.string.explore_decks), stringResource(R.string.explore_decks_note))
        decks.chunked(2).forEachIndexed { row, pair ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
            ) {
                pair.forEachIndexed { i, deck ->
                    val type = deck.type ?: return@forEachIndexed
                    DeckCard(
                        deckLook(deck, type, explore.premium),
                        { actions.onDeck(deck) },
                        Modifier.weight(1f).fillMaxHeight().cardIn(row * 2 + i),
                    )
                }
                if (pair.size == 1) {
                    androidx.compose.foundation.layout
                        .Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun storyNumbers(
    story: com.hypergrapher.flove.core.model.games.GameStory,
    wishes: Boolean,
): List<StoryNumber> =
    listOf(
        StoryNumber(story.rounds.toString(), pluralStringResource(R.plurals.explore_story_rounds, story.rounds)),
        StoryNumber(story.learned.toString(), pluralStringResource(R.plurals.explore_story_learned, story.learned)),
        if (wishes) {
            StoryNumber(story.wishes.toString(), pluralStringResource(R.plurals.explore_story_wishes, story.wishes))
        } else {
            StoryNumber(
                story.reactions.toString(),
                pluralStringResource(R.plurals.explore_story_reactions, story.reactions),
            )
        },
    )

/** Team numbers and how Know Me grows; tapping it leads to What we've learned. */
@Composable
internal fun StorySection(
    explore: ExploreState,
    routes: ExploreRoutes,
    modifier: Modifier = Modifier,
) {
    val story = explore.story
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        if (story.rounds == 0) {
            NotedHeader(stringResource(R.string.explore_story), null)
            KindNote(
                AnnotatedString(stringResource(R.string.explore_story_empty)),
                FloveIcons.Sparkles,
                tint = FloveTheme.colors.violet2,
            )
            return@Column
        }
        SectionHeader(
            stringResource(R.string.explore_story),
            actionText = stringResource(R.string.explore_story_history),
            onAction = { routes.onHistory(null) },
        )
        StoryChartCard(story, routes.onLearned, wishes = true)
        ListGroup {
            ListRow(
                stringResource(R.string.learned_title),
                icon = FloveIcons.HeartHandshake,
                subtitle = stringResource(R.string.explore_story_learned_text),
                divider = false,
                onClick = routes.onLearned,
            )
        }
    }
}

@Composable
internal fun StoryChartCard(
    story: com.hypergrapher.flove.core.model.games.GameStory,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    wishes: Boolean = false,
    sparkline: Boolean = true,
) {
    val locale = LocalConfiguration.current.locales[0]
    val trend = if (sparkline) story.trend.filter { it.total > 0 } else emptyList()
    val first = trend.firstOrNull()
    val last = trend.lastOrNull()
    StoryCard(
        storyNumbers(story, wishes),
        trend.map { it.count.toFloat() / it.total },
        stringResource(R.string.explore_story_chart),
        last
            ?.let {
                val month =
                    it.at
                        .atZone(
                            ZoneId.systemDefault(),
                        ).month
                        .getDisplayName(TextStyle.SHORT, locale)
                stringResource(R.string.explore_story_latest, it.count, it.total, month)
            }.orEmpty(),
        if (first != null && last != null) {
            stringResource(R.string.explore_story_chart_cd, first.count, first.total, last.count, last.total)
        } else {
            ""
        },
        onClick,
        modifier,
    )
}

@Composable
internal fun LatelySection(
    explore: ExploreState,
    state: ExploreUiState,
    routes: ExploreRoutes,
    modifier: Modifier = Modifier,
) {
    if (explore.recent.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        SectionHeader(
            stringResource(R.string.explore_lately),
            actionText = stringResource(R.string.explore_story_history),
            onAction = { routes.onHistory(null) },
        )
        explore.recent.forEach { round ->
            round.type?.let { RoundRow(finishedLook(round, it, state.now), { routes.onRound(round.id) }) }
        }
    }
}
