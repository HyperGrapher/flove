package com.hypergrapher.flove.feature.extras

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.ExtrasRepository
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.model.games.BucketItem
import com.hypergrapher.flove.core.model.games.BucketRules
import com.hypergrapher.flove.core.model.games.DateIdea
import com.hypergrapher.flove.core.model.games.DateIdeas
import com.hypergrapher.flove.core.model.games.ExtrasState
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.games.WishState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DateIdeasUiState(
    val people: GamePeople = GamePeople(),
    /** Null until they were fetched for this filter. */
    val deck: DateIdeas? = null,
    val tag: String? = null,
    val failed: Boolean = false,
    /** What we both want, from the last state. */
    val matches: List<DateIdea> = emptyList(),
    val extras: ExtrasState? = null,
    /** A match this phone has not shown yet, over the whole screen: mine, or one the other completed (review M16 M4). */
    val match: DateIdea? = null,
    val showMatches: Boolean = false,
    val notice: ExtrasNotice? = null,
) {
    val top: DateIdea? get() = deck?.ideas?.firstOrNull()

    fun wish(idea: DateIdea): WishState = BucketRules.wishState(extras, BucketItem.DATE_IDEA, idea.key, idea.title)
}

/** Date ideas: a private vote on each; only what we both want is ever shown (docs/design/13-explore-games.md §9). */
@HiltViewModel(assistedFactory = DateIdeasViewModel.Factory::class)
class DateIdeasViewModel
    @AssistedInject
    constructor(
        @Assisted matches: Boolean,
        private val extras: ExtrasRepository,
        people: GamePeopleSource,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(matches: Boolean): DateIdeasViewModel
        }

        private val local = MutableStateFlow(DateIdeasUiState(showMatches = matches))

        /** Voted on this phone, so a list fetched while a vote is on its way does not bring it back. */
        private val voted = mutableSetOf<String>()

        val state: StateFlow<DateIdeasUiState> =
            combine(local, people.people, extras.state, extras.unseenMatches) { l, who, stored, unseen ->
                l.copy(
                    people = who,
                    extras = stored,
                    matches = stored?.matches.orEmpty(),
                    match = l.match ?: unseen.firstOrNull(),
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), local.value)

        suspend fun whileOnScreen() {
            // before the first fetch nothing is news yet
            if (extras.refresh() is Outcome.Success) extras.prepareMatches()
            if (local.value.deck == null) load(local.value.tag)
        }

        fun onRetry() {
            viewModelScope.launch { load(local.value.tag) }
        }

        private suspend fun load(tag: String?) {
            local.update { it.copy(failed = false) }
            val result = extras.dateIdeas(tag)
            local.update { l ->
                if (l.tag != tag) return@update l
                when (result) {
                    is Outcome.Failure -> {
                        l.copy(failed = l.deck == null)
                    }

                    is Outcome.Success -> {
                        l.copy(
                            deck =
                                result.value.copy(
                                    ideas =
                                        result.value.ideas.filter {
                                            it.id !in
                                                voted
                                        },
                                ),
                        )
                    }
                }
            }
        }

        fun onTag(tag: String?) {
            local.update { it.copy(tag = tag, deck = null) }
            onRetry()
        }

        /** The card goes at once; a vote that does not arrive puts it back on top. */
        fun onVote(vote: String) {
            val idea = local.value.top ?: return
            voted += idea.id
            local.update { it.copy(deck = it.deck?.copy(ideas = it.deck.ideas.drop(1))) }
            viewModelScope.launch {
                when (val result = extras.vote(idea.id, vote)) {
                    is Outcome.Success -> {
                        if (result.value) local.update { it.copy(match = idea) }
                        if (local.value.deck
                                ?.ideas
                                ?.isEmpty() == true
                        ) {
                            load(local.value.tag)
                        }
                    }

                    is Outcome.Failure -> {
                        voted -= idea.id
                        local.update { l ->
                            l.copy(
                                deck = l.deck?.copy(ideas = listOf(idea) + l.deck.ideas.filter { it.id != idea.id }),
                                notice = result.error.notice(),
                            )
                        }
                    }
                }
            }
        }

        fun onAdd(idea: DateIdea) {
            viewModelScope.launch {
                val result = extras.addToBucket(idea.title, BucketItem.DATE_IDEA, idea.key)
                local.update {
                    it.copy(notice = (result as? Outcome.Failure)?.error?.notice() ?: ExtrasNotice.OnList)
                }
            }
        }

        fun onShowMatches(show: Boolean) = local.update { it.copy(showMatches = show) }

        fun onMatchSeen() {
            val match = state.value.match ?: return
            viewModelScope.launch {
                extras.markMatchSeen(match.id)
                local.update { it.copy(match = null) }
            }
        }

        fun onNoticeShown() = local.update { it.copy(notice = null) }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
