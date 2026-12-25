package com.hypergrapher.flove.feature.songgames

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.common.getOrNull
import com.hypergrapher.flove.core.data.ClipPlayback
import com.hypergrapher.flove.core.data.ClipPlayer
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.data.PlaybackController
import com.hypergrapher.flove.core.data.WhoRepository
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.music.ClipRules
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.SongClip
import com.hypergrapher.flove.core.model.music.WhoAnswer
import com.hypergrapher.flove.core.model.music.WhoList
import com.hypergrapher.flove.core.model.music.WhoQuestion
import com.hypergrapher.flove.core.model.music.WhoRound
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

enum class WhoNotice { Offline, Failed, Limit }

data class WhoUi(
    val people: GamePeople = GamePeople(),
    /** Null until it was fetched once on this phone. */
    val list: WhoList? = null,
    val starting: Boolean = false,
    val notice: WhoNotice? = null,
) {
    val waiting: List<WhoRound> get() =
        list
            ?.rounds
            .orEmpty()
            .filter { it.waitsFor(people.myId) }
            .reversed()
    val others: List<WhoRound> get() = list?.rounds.orEmpty().filterNot { it.waitsFor(people.myId) }
}

/** "Who sent it?": what waits, the rounds so far, and a new one (docs/design/14-music.md 6.2). */
@HiltViewModel
class WhoViewModel
    @Inject
    constructor(
        private val who: WhoRepository,
        people: GamePeopleSource,
    ) : ViewModel() {
        private data class Doing(
            val starting: Boolean = false,
            val notice: WhoNotice? = null,
        )

        private val doing = MutableStateFlow(Doing())

        val state: StateFlow<WhoUi> =
            combine(who.list, people.people, doing) { list, us, now -> WhoUi(us, list, now.starting, now.notice) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), WhoUi())

        fun onStart() {
            viewModelScope.launch {
                val fetched = who.refresh()
                doing.update { it.copy(notice = fetched.whoNotice().takeIf { state.value.list == null }) }
            }
        }

        fun play(onRound: (String) -> Unit) {
            if (doing.value.starting) return
            doing.value = Doing(starting = true)
            viewModelScope.launch {
                val answer = who.start()
                doing.value = Doing(notice = answer.whoNotice())
                if (answer is Outcome.Success) onRound(answer.value)
            }
        }
    }

private fun Outcome<*>.whoNotice(): WhoNotice? {
    val error = (this as? Outcome.Failure)?.error ?: return null
    return when (error) {
        FloveError.Network -> WhoNotice.Offline
        is FloveError.LimitReached -> WhoNotice.Limit
        else -> WhoNotice.Failed
    }
}

data class WhoRoundUi(
    val people: GamePeople = GamePeople(),
    val round: WhoRound? = null,
    val gone: Boolean = false,
    /** Which of the five I am at. */
    val index: Int = 0,
    val answers: Map<String, WhoPick> = emptyMap(),
    val playback: ClipPlayback = ClipPlayback(),
    val way: PlayWay = PlayWay.InBrowser,
    val sending: Boolean = false,
    val notice: WhoNotice? = null,
    /** I have just sent my answers from this page. */
    val justPlayed: Boolean = false,
) {
    val asking: Boolean get() = round?.waitsFor(people.myId) == true
    val question: WhoQuestion? get() = round?.questions?.getOrNull(index)
    val pick: WhoPick get() = question?.let { answers[it.songId] } ?: WhoPick()
    val last: Boolean get() = round != null && index == round.questions.lastIndex
}

/** An answer that is not complete yet. */
data class WhoPick(
    val who: String? = null,
    val month: LocalDate? = null,
) {
    val answer: WhoAnswer? get() = if (who != null && month != null) WhoAnswer(who, month) else null
}

/** Five songs, one after the other, and then how we both did. */
@HiltViewModel
class WhoRoundViewModel
    @Inject
    constructor(
        private val who: WhoRepository,
        private val clips: ClipPlayer,
        private val playback: PlaybackController,
        people: GamePeopleSource,
    ) : ViewModel() {
        private data class Doing(
            val looked: Boolean = false,
            val index: Int = 0,
            val answers: Map<String, WhoPick> = emptyMap(),
            val sending: Boolean = false,
            val notice: WhoNotice? = null,
            val justPlayed: Boolean = false,
        )

        private val id = MutableStateFlow<String?>(null)
        private val doing = MutableStateFlow(Doing())

        val state: StateFlow<WhoRoundUi> =
            combine(
                combine(who.list, id) { list, which -> list?.rounds?.firstOrNull { it.id == which } },
                people.people,
                doing,
                clips.state,
                playback.state,
            ) { round, us, now, clip, spotify ->
                WhoRoundUi(
                    people = us,
                    round = round,
                    gone = round == null && now.looked,
                    index = now.index,
                    answers = now.answers,
                    playback = clip,
                    way = spotify.way,
                    sending = now.sending,
                    notice = now.notice,
                    justPlayed = now.justPlayed,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), WhoRoundUi())

        fun start(roundId: String) {
            if (id.value == roundId) return
            id.value = roundId
            viewModelScope.launch {
                val fetched = who.refresh()
                doing.update {
                    it.copy(
                        looked = fetched is Outcome.Success,
                        notice = fetched.whoNotice().takeIf { state.value.round == null },
                    )
                }
            }
            viewModelScope.launch {
                state.first { it.round != null && it.people.myId.isNotEmpty() }
                if (state.value.asking) hear()
            }
        }

        /** The song of this question starts by itself where Spotify can. */
        private fun hear() {
            val question =
                state.value.round
                    ?.questions
                    ?.getOrNull(doing.value.index) ?: return
            if (playback.state.value.way == PlayWay.Here) play(question) else clips.stop()
        }

        fun listen() = state.value.question?.let(::play) ?: Unit

        private fun play(question: WhoQuestion) {
            val ref = question.card.spotifyRef
            if (ref == null) {
                clips.stop()
                return
            }
            clips.toggle(question.songId) { SongClip(ref.id, ClipRules.WHO_START_MS, ClipRules.WHO_MS) }
        }

        fun pick(change: (WhoPick) -> WhoPick) {
            val questions = state.value.round?.questions ?: return
            // by our own index, not the state's: a quick tap after "Next song" is for the next song
            doing.update {
                val song = questions.getOrNull(it.index)?.songId ?: return@update it
                it.copy(answers = it.answers + (song to change(it.answers[song] ?: WhoPick())), notice = null)
            }
        }

        fun previous() {
            doing.update { it.copy(index = (it.index - 1).coerceAtLeast(0), notice = null) }
            hear()
        }

        fun next() {
            val round = state.value.round ?: return
            val now = doing.value
            val song = round.questions.getOrNull(now.index)?.songId
            if (now.answers[song]?.answer == null || now.sending) return
            if (now.index == round.questions.lastIndex) {
                send(round)
            } else {
                doing.update { it.copy(index = it.index + 1, notice = null) }
                hear()
            }
        }

        private fun send(round: WhoRound) {
            val answers =
                doing.value.answers
                    .mapNotNull { (song, pick) -> pick.answer?.let { song to it } }
                    .toMap()
            clips.stop()
            doing.update { it.copy(sending = true, notice = null) }
            viewModelScope.launch {
                val answer = who.answer(round.id, answers)
                doing.update {
                    it.copy(sending = false, notice = answer.whoNotice(), justPlayed = answer is Outcome.Success)
                }
            }
        }

        fun onStop() = clips.stop()

        override fun onCleared() = clips.stop()
    }
