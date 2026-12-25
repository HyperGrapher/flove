package com.hypergrapher.flove.feature.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.InStep
import com.hypergrapher.flove.core.data.ListenTogether
import com.hypergrapher.flove.core.data.RitualsRepository
import com.hypergrapher.flove.core.data.ServerClock
import com.hypergrapher.flove.core.data.SongsRepository
import com.hypergrapher.flove.core.data.StepState
import com.hypergrapher.flove.core.model.music.ListenSession
import com.hypergrapher.flove.core.model.music.ListenState
import com.hypergrapher.flove.core.model.music.PlayableSong
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/** Why something about listening together didn't work. */
enum class ListenTrouble { Offline, NotInSpotify, Full, Gone, Failed }

enum class ListenPhase {
    /** Nobody listens, and nobody asked. */
    Nobody,

    /** My partner asked me. */
    Invited,

    /** I asked my partner. */
    Asked,

    /** The invitation ran out, was taken back or was answered with "Not now". */
    NoAnswer,

    /** Both said yes, and the song is being loaded. */
    Waiting,
    On,

    /** One of us left. */
    Over,
}

data class ListenUi(
    val people: SongPeople = SongPeople(),
    val session: ListenSession? = null,
    val step: StepState = StepState(),
    val offline: Boolean = false,
    /** The server's time, to the few seconds. */
    val now: Instant = Instant.EPOCH,
    val busy: Boolean = false,
    val trouble: ListenTrouble? = null,
    /** How many songs "Keep these songs" added. */
    val kept: Int? = null,
    /** The heart after we listened is sent. */
    val heartSent: Boolean = false,
) {
    val phase: ListenPhase
        get() {
            val session = session ?: return ListenPhase.Nobody
            val old = Duration.between(session.createdAt, now) >= ListenSession.INVITATION
            return when (session.state) {
                ListenState.Waiting -> ListenPhase.Waiting
                ListenState.On -> ListenPhase.On
                ListenState.Over -> if (session.beganAt == null) ListenPhase.NoAnswer else ListenPhase.Over
                ListenState.Invited if old -> ListenPhase.NoAnswer
                ListenState.Invited if session.startedBy == people.myId -> ListenPhase.Asked
                ListenState.Invited -> ListenPhase.Invited
            }
        }

    val partnerId: String? get() = session?.let { it.here + it.startedBy }?.firstOrNull { it != people.myId }

    /** My partner's Spotify can't be started from Flove. Only known once they are there. */
    val partnerStartsByHand: Boolean
        get() = partnerId.let { it != null && session?.joined == true && it !in session.canPlay }

    /** "10:14 PM for you, 8:14 for Deniz" only when the clocks differ. */
    val otherZone: ZoneId?
        get() {
            val there = people.partnerZone ?: return null
            val here = ZoneId.systemDefault()
            return there.takeIf { it.rules.getOffset(now) != here.rules.getOffset(now) }
        }
}

/** The page of "Listen together", its banner and its small bar (docs/design/14-music.md 8). */
@HiltViewModel
@Suppress("TooManyFunctions") // one per button
class ListenViewModel
    @Inject
    constructor(
        private val together: ListenTogether,
        private val inStep: InStep,
        private val songs: SongsRepository,
        private val rituals: RitualsRepository,
        private val time: ServerClock,
        people: SongPeopleSource,
    ) : ViewModel() {
        private data class Doing(
            val busy: Boolean = false,
            val trouble: ListenTrouble? = null,
            val kept: Int? = null,
            val heartSent: Boolean = false,
        )

        private val doing = MutableStateFlow(Doing())

        private val ticks: Flow<Instant> =
            flow {
                while (true) {
                    emit(time.now())
                    delay(TICK_MS)
                }
            }

        private data class Course(
            val step: StepState,
            val offline: Boolean,
        )

        private val course = combine(inStep.state, together.offline, ::Course)

        val state: StateFlow<ListenUi> =
            combine(people.people, together.state, course, doing, ticks) { people, session, course, doing, _ ->
                ListenUi(
                    people,
                    session,
                    course.step,
                    course.offline,
                    time.now(),
                    doing.busy,
                    doing.trouble,
                    doing.kept,
                    doing.heartSent,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ListenUi())

        /** Hearts of my partner. */
        val hearts: SharedFlow<Unit> = together.hearts

        fun serverNow(): Instant = time.now()

        suspend fun stay(): Nothing = together.stay()

        /** Asks my partner; while we listen, [song] plays for both. [fill] puts some of Our songs behind it. */
        fun invite(
            song: PlayableSong,
            positionMs: Long = 0,
            fill: Boolean = false,
            onDone: () -> Unit = {},
        ) = run(onDone) {
            found(song) { found ->
                val asked = together.invite(found, positionMs)
                if (asked is Outcome.Success && fill) together.fill()
                asked
            }
        }

        fun join(onDone: () -> Unit = {}) = run(onDone) { together.join().trouble() }

        fun startAnyway() = run { together.startAnyway().trouble() }

        fun leave(onDone: () -> Unit = {}) = run(onDone) { together.leave().trouble() }

        fun toggle() {
            val session = together.state.value ?: return
            viewModelScope.launch { if (session.playing) together.pause() else together.play() }
        }

        fun seekTo(positionMs: Long) {
            viewModelScope.launch { together.seekTo(positionMs) }
        }

        fun next() {
            viewModelScope.launch { together.next() }
        }

        /** Spotify is asked again: after a call, after connecting it, after an error. */
        fun again() = inStep.again()

        fun add(song: PlayableSong) = run { found(song, together::add) }

        fun fill() = run { together.fill().trouble() }

        fun drop(id: String) = run { together.drop(id).trouble() }

        fun sendHeart() = together.sendHeart()

        /** After we listened: "thinking of you", as on Home. */
        fun sendLastHeart() =
            run {
                val sent = rituals.sendNudge()
                if (sent is Outcome.Success) doing.update { it.copy(heartSent = true) }
                sent.trouble()
            }

        fun keepSongs() =
            run {
                val kept = together.keepSongs()
                if (kept is Outcome.Success) {
                    doing.update { it.copy(kept = kept.value) }
                    songs.refresh()
                }
                kept.trouble()
            }

        fun closeTrouble() = doing.update { it.copy(trouble = null) }

        /** [song] as Spotify has it, or the words that it doesn't. */
        private suspend fun found(
            song: PlayableSong,
            then: suspend (PlayableSong) -> Outcome<Unit>,
        ): ListenTrouble? {
            val found = songs.withSpotify(song)
            return if (found.spotifyRef == null) ListenTrouble.NotInSpotify else then(found).trouble()
        }

        private fun run(
            onDone: () -> Unit = {},
            what: suspend () -> ListenTrouble?,
        ) {
            if (doing.value.busy) return
            doing.update { it.copy(busy = true, trouble = null) }
            viewModelScope.launch {
                val trouble = what()
                doing.update { it.copy(busy = false, trouble = trouble) }
                if (trouble == null) onDone()
            }
        }

        private fun Outcome<*>.trouble(): ListenTrouble? =
            when (val error = (this as? Outcome.Failure)?.error) {
                null -> {
                    null
                }

                FloveError.Network -> {
                    ListenTrouble.Offline
                }

                is FloveError.LimitReached -> {
                    ListenTrouble.Full
                }

                is FloveError.Validation -> {
                    if (error.field ==
                        "song"
                    ) {
                        ListenTrouble.NotInSpotify
                    } else {
                        ListenTrouble.Failed
                    }
                }

                FloveError.Expired, FloveError.Conflict, FloveError.NotFound -> {
                    ListenTrouble.Gone
                }

                else -> {
                    ListenTrouble.Failed
                }
            }

        private companion object {
            const val TICK_MS = 2_000L
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
