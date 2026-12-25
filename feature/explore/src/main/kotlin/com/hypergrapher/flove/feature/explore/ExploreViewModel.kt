package com.hypergrapher.flove.feature.explore

import androidx.compose.runtime.key
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.ExtrasRepository
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.data.GamesLive
import com.hypergrapher.flove.core.data.GamesRepository
import com.hypergrapher.flove.core.data.PartnerPlace
import com.hypergrapher.flove.core.data.RoundsRepository
import com.hypergrapher.flove.core.data.WhoRepository
import com.hypergrapher.flove.core.datastore.UserPreferences
import com.hypergrapher.flove.core.model.games.CheckInRules
import com.hypergrapher.flove.core.model.games.CheckInValue
import com.hypergrapher.flove.core.model.games.DeckPrompts
import com.hypergrapher.flove.core.model.games.ExploreRules
import com.hypergrapher.flove.core.model.games.ExploreState
import com.hypergrapher.flove.core.model.games.ExtrasState
import com.hypergrapher.flove.core.model.games.GameDeck
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.music.RoundList
import com.hypergrapher.flove.core.model.music.RoundStage
import com.hypergrapher.flove.core.model.music.WhoList
import com.hypergrapher.flove.core.ui.games.partner
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** The sheet over Explore or a type page. */
sealed interface ExploreSheet {
    data object Comfort : ExploreSheet

    /** The prompts of a deck; null while they are fetched. */
    data class Deck(
        val deck: GameDeck,
        val prompts: DeckPrompts? = null,
        val failed: Boolean = false,
    ) : ExploreSheet

    data class Premium(
        val deck: String?,
    ) : ExploreSheet
}

/** What my partner sent in the song games that I haven't answered yet. */
data class SongGamesWaiting(
    val hum: Boolean = false,
    val clip: Boolean = false,
    val who: Boolean = false,
)

private fun songGamesWaiting(
    rounds: RoundList?,
    who: WhoList?,
    me: String,
): SongGamesWaiting {
    val toGuess = rounds?.rounds.orEmpty().filter { it.stage(me) == RoundStage.Guess }
    return SongGamesWaiting(
        hum = toGuess.any { !it.isClip },
        clip = toGuess.any { it.isClip },
        who = who?.rounds.orEmpty().any { it.waitsFor(me) },
    )
}

/** What went wrong with the last tap. */
enum class ExploreNotice { Offline, OfflineChange, DeckEmpty, Failed }

data class ExploreUiState(
    /** Null until Explore was fetched once on this phone. */
    val explore: ExploreState? = null,
    /** The check-in, the cup, the bucket list…; null until they were fetched once. */
    val extras: ExtrasState? = null,
    /** What I answered of this week's check-in on this phone. */
    val checkInDraft: Map<String, CheckInValue> = emptyMap(),
    val people: GamePeople = GamePeople(),
    val songGames: SongGamesWaiting = SongGamesWaiting(),
    val partnerHere: PartnerPlace? = null,
    val now: Instant = Instant.EPOCH,
    val sheet: ExploreSheet? = null,
    val comfortFailed: Boolean = false,
    /** The first fetch failed and there is nothing to show. */
    val failed: Boolean = false,
    /** The deck a round is being started of. */
    val starting: String? = null,
    val notice: ExploreNotice? = null,
)

sealed interface ExploreNav {
    data class Round(
        val roundId: String,
    ) : ExploreNav

    data class Intro(
        val deck: String,
        val live: Boolean,
    ) : ExploreNav
}

/** Explore and the type pages (docs/design/13-explore-games.md §5, §6). */
@HiltViewModel
class ExploreViewModel
    @Inject
    constructor(
        private val games: GamesRepository,
        private val extras: ExtrasRepository,
        private val live: GamesLive,
        people: GamePeopleSource,
        private val clock: Clock,
        private val rounds: RoundsRepository,
        private val who: WhoRepository,
        private val preferences: UserPreferences,
    ) : ViewModel() {
        private data class Page(
            val sheet: ExploreSheet? = null,
            val comfortFailed: Boolean = false,
            val failed: Boolean = false,
            val starting: String? = null,
            val notice: ExploreNotice? = null,
        )

        private val page = MutableStateFlow(Page())

        @OptIn(ExperimentalCoroutinesApi::class)
        private val beyond: Flow<Pair<ExtrasState?, Map<String, CheckInValue>>> =
            extras.state.flatMapLatest { state ->
                val id = state?.let(CheckInRules::current)?.id ?: return@flatMapLatest flowOf(state to emptyMap())
                extras.draft(id).map { draft -> state to draft.mapNotNull { (k, v) -> v?.let { k to it } }.toMap() }
            }
        private val navigation = Channel<ExploreNav>(Channel.BUFFERED)
        val nav: Flow<ExploreNav> = navigation.receiveAsFlow()

        private val minutes =
            flow {
                while (true) {
                    emit(clock.now())
                    delay(TICK_MILLIS)
                }
            }

        val state: StateFlow<ExploreUiState> =
            combine(
                combine(
                    games.explore,
                    combine(beyond, combine(rounds.list, who.list, ::Pair)) { (known, draft), games ->
                        Triple(known, draft, games)
                    },
                    ::Pair,
                ),
                people.people,
                live.partner,
                page,
                minutes,
            ) { (explore, more), us, here, p, now ->
                ExploreUiState(
                    explore = explore,
                    extras = more.first,
                    checkInDraft = more.second,
                    people = us,
                    songGames = songGamesWaiting(more.third.first, more.third.second, us.myId),
                    partnerHere = here,
                    now = now,
                    sheet = p.sheet,
                    comfortFailed = p.comfortFailed,
                    failed = p.failed && explore == null,
                    starting = p.starting,
                    notice = p.notice,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ExploreUiState())

        /** Runs while the screen is on: I am in the games' room, and the state is fresh. */
        suspend fun whileOnScreen() {
            onRetry()
            live.stay()
        }

        fun onRetry() {
            viewModelScope.launch {
                page.update { it.copy(failed = false) }
                launch { extras.refresh() }
                launch { rounds.refresh() }
                launch { who.refresh() }
                val result = games.refreshExplore()
                // over a cached Explore a toast says that it is old (review M14 L8)
                val stale = result is Outcome.Failure && games.explore.first() != null
                val notice =
                    (result as? Outcome.Failure)?.takeIf { stale }?.let {
                        if (it.error == FloveError.Network) ExploreNotice.Offline else ExploreNotice.Failed
                    }
                page.update { it.copy(failed = result is Outcome.Failure, notice = notice ?: it.notice) }
            }
        }

        fun onComfort() = page.update { it.copy(sheet = ExploreSheet.Comfort, comfortFailed = false) }

        fun onPickComfort(level: Int) {
            viewModelScope.launch {
                val result = games.setComfort(level)
                page.update { it.copy(comfortFailed = result is Outcome.Failure) }
            }
        }

        fun onCloseSheet() = page.update { it.copy(sheet = null) }

        fun onNoticeShown() = page.update { it.copy(notice = null) }

        /** A deck of the grid: a round that is open goes on, a crowned deck explains Premium, else its prompts. */
        fun onDeck(deck: GameDeck) {
            val open = deck.openRound
            when {
                open != null -> navigation.trySend(ExploreNav.Round(open))
                !canStart(deck) -> onUnlock(deck)
                else -> onPrompts(deck)
            }
        }

        fun onPrompts(deck: GameDeck) {
            page.update { it.copy(sheet = ExploreSheet.Deck(deck)) }
            viewModelScope.launch {
                val result = games.deckPrompts(deck.key)
                page.update { p ->
                    val sheet = p.sheet as? ExploreSheet.Deck
                    if (sheet?.deck?.key != deck.key) return@update p
                    p.copy(
                        sheet =
                            when (result) {
                                is Outcome.Success -> sheet.copy(prompts = result.value, failed = false)
                                is Outcome.Failure -> sheet.copy(failed = true)
                            },
                    )
                }
            }
        }

        /** A free check-up that is used up for this month is not a deck to unlock, so the sheet names no deck. */
        fun onUnlock(deck: GameDeck) =
            page.update { it.copy(sheet = ExploreSheet.Premium(deck.title.takeIf { deck.premium })) }

        /**
         * Starts a round. The first one of a type on this phone, and every start with [intro] (the type page),
         * shows how it goes first; later ones open right away.
         */
        fun onStart(
            deck: GameDeck,
            intro: Boolean = false,
        ) {
            val open = deck.openRound
            when {
                open != null -> {
                    goTo(ExploreNav.Round(open))
                }

                !canStart(deck) -> {
                    onUnlock(deck)
                }

                else -> {
                    viewModelScope.launch {
                        // each partner sees it once, whoever played the type first (review M14 L4)
                        val first = deck.typeKey !in preferences.seenGameIntros.first()
                        if (intro || first) showIntro(deck, live = false) else start(deck)
                    }
                }
            }
        }

        /** "Play live": joins the round the partner is in, or opens the intro of a live round. */
        fun onPlayLive() {
            val explore = state.value.explore ?: return
            val joined =
                state.value.partnerHere
                    ?.roundId
                    ?.takeIf { id -> explore.open.any { it.id == id } }
            when {
                joined != null -> goTo(ExploreNav.Round(joined))
                else -> ExploreRules.liveDeck(explore)?.let { viewModelScope.launch { showIntro(it, live = true) } }
            }
        }

        private suspend fun showIntro(
            deck: GameDeck,
            live: Boolean,
        ) {
            preferences.markGameIntroSeen(deck.typeKey)
            goTo(ExploreNav.Intro(deck.key, live))
        }

        private fun goTo(target: ExploreNav) {
            page.update { it.copy(sheet = null) }
            navigation.trySend(target)
        }

        private fun start(deck: GameDeck) {
            if (page.value.starting != null) return
            page.update { it.copy(starting = deck.key) }
            viewModelScope.launch {
                when (val result = games.start(deck.key, live = false)) {
                    is Outcome.Success -> goTo(ExploreNav.Round(result.value))
                    is Outcome.Failure -> onStartFailed(deck, result.error)
                }
                page.update { it.copy(starting = null) }
            }
        }

        private fun onStartFailed(
            deck: GameDeck,
            error: FloveError,
        ) {
            if (error is FloveError.PremiumRequired || error is FloveError.LimitReached) return onUnlock(deck)
            val notice =
                when (error) {
                    FloveError.Network -> ExploreNotice.Offline
                    FloveError.Validation("deck_empty") -> ExploreNotice.DeckEmpty
                    else -> ExploreNotice.Failed
                }
            page.update { it.copy(notice = notice, sheet = null) }
        }

        private fun canStart(deck: GameDeck) =
            ExploreRules.canStart(
                deck,
                state.value.explore
                    ?.premium == true,
            )

        private companion object {
            const val TICK_MILLIS = 30_000L
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
