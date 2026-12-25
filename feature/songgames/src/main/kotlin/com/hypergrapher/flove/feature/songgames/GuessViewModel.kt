package com.hypergrapher.flove.feature.songgames

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.data.HumPlayback
import com.hypergrapher.flove.core.data.HumPlayer
import com.hypergrapher.flove.core.data.RoundsRepository
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.HumRules
import com.hypergrapher.flove.core.model.music.RoundStage
import com.hypergrapher.flove.core.model.music.RoundVerdict
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What is on its way to the server. */
enum class GuessBusy { Hint, Guess, GiveUp, Judge, Save, Delete }

enum class GuessNotice { Offline, Failed }

data class GuessUi(
    val people: GamePeople = GamePeople(),
    val round: GuessRound? = null,
    /** The round was taken back, or never was ours. */
    val gone: Boolean = false,
    val guess: String = "",
    val playback: HumPlayback = HumPlayback(),
    val busy: GuessBusy? = null,
    val notice: GuessNotice? = null,
    /** I have just guessed it on this page, so there is something to celebrate. */
    val justGuessed: Boolean = false,
) {
    val stage: RoundStage? get() = round?.stage(people.myId)
    val mine: Boolean get() = round != null && round.sender == people.myId
}

/** One round, whatever it asks of me. It serves every kind of round (docs/design/14-music.md 6). */
@HiltViewModel
class GuessViewModel
    @Inject
    constructor(
        private val rounds: RoundsRepository,
        private val player: HumPlayer,
        people: GamePeopleSource,
    ) : ViewModel() {
        private data class Doing(
            val looked: Boolean = false,
            val guess: String = "",
            val busy: GuessBusy? = null,
            val notice: GuessNotice? = null,
            val justGuessed: Boolean = false,
        )

        private val id = MutableStateFlow<String?>(null)
        private val doing = MutableStateFlow(Doing())

        val state: StateFlow<GuessUi> =
            combine(rounds.list, id, people.people, doing, player.state) { list, which, who, now, playback ->
                val round = list?.rounds?.firstOrNull { it.id == which }
                GuessUi(
                    people = who,
                    round = round,
                    // my own deletion closes the page instead
                    gone = round == null && now.looked && now.busy != GuessBusy.Delete,
                    guess = now.guess,
                    playback = playback,
                    busy = now.busy,
                    notice = now.notice,
                    justGuessed = now.justGuessed,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), GuessUi())

        fun start(roundId: String) {
            id.value = roundId
            viewModelScope.launch {
                val fetched = rounds.refresh()
                doing.update { now ->
                    now.copy(
                        looked = fetched is Outcome.Success,
                        // a round that is here already needs no word about the network
                        notice = notice(fetched).takeIf { state.value.round == null },
                    )
                }
            }
        }

        fun listen() {
            val round = state.value.round ?: return
            round.path?.let { player.toggle(round.id, it) }
        }

        fun type(guess: String) = doing.update { it.copy(guess = guess.take(HumRules.TEXT_MAX), notice = null) }

        fun openHint() = act(GuessBusy.Hint) { rounds.openHint(it) }

        fun guess() {
            val typed = doing.value.guess.trim()
            if (typed.isEmpty()) return
            act(GuessBusy.Guess) { round ->
                player.stop()
                rounds.guess(round, typed).also { answer ->
                    val right = (answer as? Outcome.Success)?.value?.verdict == RoundVerdict.Yes
                    doing.update { it.copy(justGuessed = right) }
                }
            }
        }

        fun giveUp() =
            act(GuessBusy.GiveUp) {
                player.stop()
                rounds.guess(it, null)
            }

        fun judge(verdict: RoundVerdict) = act(GuessBusy.Judge) { rounds.judge(it, verdict) }

        fun save() = act(GuessBusy.Save) { rounds.save(it) }

        /** Takes my round back, and my voice with it. */
        fun delete(onDone: () -> Unit) =
            act(GuessBusy.Delete, onDone) {
                player.stop()
                rounds.delete(it)
            }

        fun onStop() = player.stop()

        private fun act(
            what: GuessBusy,
            onDone: () -> Unit = {},
            call: suspend (String) -> Outcome<*>,
        ) {
            val round = state.value.round ?: return
            if (doing.value.busy != null) return
            doing.update { it.copy(busy = what, notice = null) }
            viewModelScope.launch {
                val answer = call(round.id)
                if (answer is Outcome.Success) onDone()
                doing.update { it.copy(busy = null, notice = notice(answer)) }
            }
        }

        private fun notice(answer: Outcome<*>): GuessNotice? =
            when {
                answer !is Outcome.Failure -> null
                answer.error == FloveError.Network -> GuessNotice.Offline
                else -> GuessNotice.Failed
            }

        override fun onCleared() = player.stop()
    }
