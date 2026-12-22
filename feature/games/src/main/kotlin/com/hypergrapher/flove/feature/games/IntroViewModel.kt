package com.hypergrapher.flove.feature.games

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.data.GamesLive
import com.hypergrapher.flove.core.data.GamesRepository
import com.hypergrapher.flove.core.model.games.ExploreState
import com.hypergrapher.flove.core.model.games.GameDeck
import com.hypergrapher.flove.core.model.games.GamePeople
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class IntroUiState(
    val explore: ExploreState? = null,
    val deck: GameDeck? = null,
    val people: GamePeople = GamePeople(),
    val partnerHere: Boolean = false,
    /** "Together now" is picked and the partner is here. */
    val live: Boolean = false,
    val starting: Boolean = false,
    val sheet: RoundSheet? = null,
    val comfortFailed: Boolean = false,
    val failed: Boolean = false,
    val notice: RoundNotice? = null,
) {
    val roundSize: Int get() = explore?.types?.firstOrNull { it.key == deck?.typeKey }?.roundSize ?: 0
}

/** Before a round starts (docs/design/13-explore-games.md §7.1). */
@HiltViewModel(assistedFactory = IntroViewModel.Factory::class)
class IntroViewModel
    @AssistedInject
    constructor(
        @Assisted private val deckKey: String,
        @Assisted live: Boolean,
        private val games: GamesRepository,
        private val room: GamesLive,
        people: GamePeopleSource,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(
                deckKey: String,
                live: Boolean,
            ): IntroViewModel
        }

        private data class Local(
            val live: Boolean,
            val starting: Boolean = false,
            val sheet: RoundSheet? = null,
            val comfortFailed: Boolean = false,
            val failed: Boolean = false,
            val notice: RoundNotice? = null,
        )

        private val local = MutableStateFlow(Local(live))
        private val navigation = Channel<RoundNav>(Channel.BUFFERED)
        val nav: Flow<RoundNav> = navigation.receiveAsFlow()

        val state: StateFlow<IntroUiState> =
            combine(games.explore, people.people, room.partner, local) { explore, who, here, l ->
                IntroUiState(
                    explore = explore,
                    deck = explore?.decks?.firstOrNull { it.key == deckKey },
                    people = who,
                    partnerHere = here != null,
                    live = l.live && here != null,
                    starting = l.starting,
                    sheet = l.sheet,
                    comfortFailed = l.comfortFailed,
                    failed = l.failed && explore == null,
                    notice = l.notice,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), IntroUiState())

        suspend fun whileOnScreen(): Unit =
            coroutineScope {
                launch { onRetry() }
                room.stay()
            }

        fun onRetry() {
            viewModelScope.launch {
                val result = games.refreshExplore()
                local.update { it.copy(failed = result is Outcome.Failure) }
            }
        }

        fun onMode(live: Boolean) = local.update { it.copy(live = live) }

        fun onSheet(sheet: RoundSheet?) = local.update { it.copy(sheet = sheet, comfortFailed = false) }

        fun onNoticeShown() = local.update { it.copy(notice = null) }

        fun onPickComfort(level: Int) {
            viewModelScope.launch {
                val result = games.setComfort(level)
                local.update { it.copy(comfortFailed = result is Outcome.Failure) }
            }
        }

        fun onStart() {
            val now = state.value
            if (now.starting || now.deck == null) return
            local.update { it.copy(starting = true) }
            viewModelScope.launch {
                val result = games.start(deckKey, now.live)
                local.update { it.copy(starting = false) }
                when (result) {
                    is Outcome.Success -> navigation.send(RoundNav.Round(result.value))
                    is Outcome.Failure -> onFailed(result, now.deck.title)
                }
            }
        }

        private fun onFailed(
            result: Outcome.Failure,
            deck: String,
        ) {
            when (result.error) {
                is FloveError.PremiumRequired -> onSheet(RoundSheet.Premium(deck))
                is FloveError.LimitReached -> onSheet(RoundSheet.Premium(null))
                else -> local.update { it.copy(notice = noticeOf(result)) }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
