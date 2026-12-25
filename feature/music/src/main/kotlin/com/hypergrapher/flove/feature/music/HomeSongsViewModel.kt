package com.hypergrapher.flove.feature.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.CurrentSongSource
import com.hypergrapher.flove.core.data.SongsRepository
import com.hypergrapher.flove.core.data.SpotifyAccountRepository
import com.hypergrapher.flove.core.data.SpotifySignal
import com.hypergrapher.flove.core.model.feed.CoupleDay
import com.hypergrapher.flove.core.model.music.CurrentSong
import com.hypergrapher.flove.core.model.music.Listening
import com.hypergrapher.flove.core.model.music.MomentSong
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

/** What the card's button found out about Spotify when it couldn't just add the song. */
enum class SpotifyHint {
    /** Nothing plays right now. */
    Quiet,

    /** Spotify has never told Flove anything: its switch is still off. */
    Setup,
}

/** My song went up a moment ago; [previous] comes back with "Undo". */
data class JustAdded(
    val song: CurrentSong,
    val previous: MomentSong?,
)

data class HomeSongsUi(
    val people: SongPeople = SongPeople(),
    /** The picks of the couple's day. */
    val theirs: Song? = null,
    val mine: Song? = null,
    val nextPick: Duration? = null,
    val theirMoment: MomentSong? = null,
    val myMoment: MomentSong? = null,
    val spotify: SpotifySignal = SpotifySignal(),
    val hint: SpotifyHint? = null,
    val added: JustAdded? = null,
    val busy: Boolean = false,
    val todayError: ShareError? = null,
    val momentError: ShareError? = null,
    /** What my partner listens to, if they show it. */
    val listening: Listening? = null,
    /** My partner sees what I listen to. */
    val iShow: Boolean = false,
    val now: Instant = Instant.EPOCH,
) {
    /** What Spotify on this phone plays, or played last. */
    val current: CurrentSong? get() = spotify.current(now)

    /** My partner changed their song within the last minute. */
    val fresh: Boolean
        get() = theirMoment != null && Duration.between(theirMoment.setAt, now) < FRESH

    /** What my partner listens to is their Song of the moment, so there is one row for both. */
    val sameSong: Boolean
        get() {
            val playing = listening?.song?.ref ?: return false
            return theirMoment != null && (theirMoment.ref == playing || theirMoment.spotifyRef == playing)
        }

    /** The playing song is already up. */
    val currentIsUp: Boolean get() = current != null && current?.ref == myMoment?.ref

    private companion object {
        val FRESH: Duration = Duration.ofMinutes(1)
    }
}

/** Today's song and Song of the moment on Home (docs/design/14-music.md 5.2). */
@HiltViewModel
class HomeSongsViewModel
    @Inject
    constructor(
        private val songs: SongsRepository,
        couples: CoupleRepository,
        people: SongPeopleSource,
        spotify: CurrentSongSource,
        private val accounts: SpotifyAccountRepository,
        private val clock: Clock,
    ) : ViewModel() {
        private data class Doing(
            val hint: SpotifyHint? = null,
            val added: JustAdded? = null,
            val busy: Boolean = false,
            val todayError: ShareError? = null,
            val momentError: ShareError? = null,
            /** The first fetch is over, however it went. */
            val asked: Boolean = false,
        )

        private val doing = MutableStateFlow(Doing())
        private var undo: Job? = null

        /** How long the offer to undo stays. Tests keep it: their clock runs ahead while Room answers. */
        internal var undoMs = UNDO_MS

        private val ticks: Flow<Instant> =
            flow {
                while (true) {
                    emit(clock.now())
                    delay(TICK_MS)
                }
            }

        private data class Ours(
            val songs: List<Song>,
            val moments: List<MomentSong>,
            val loaded: Boolean,
        )

        private val ours = combine(songs.songs, songs.moments, songs.loaded, ::Ours)

        private data class Heard(
            val here: SpotifySignal,
            val listening: Listening?,
            val iShow: Boolean,
        )

        private val heard =
            combine(spotify.signals, accounts.partnerNow, accounts.account) { here, theirs, account ->
                Heard(here, theirs, account?.showNow == true && account.works)
            }

        /** Null until the phone knows something, so the cards don't say "nobody" while Home opens. */
        val state: StateFlow<HomeSongsUi?> =
            combine(
                combine(ours, couples.observe(), ::Pair),
                people.people,
                heard,
                doing,
                ticks,
            ) { (ours, couple), who, heard, now, _ ->
                val me = who.myId
                val rule = couple?.couple?.dayRule
                val known = ours.loaded || now.asked || ours.songs.isNotEmpty() || ours.moments.isNotEmpty()
                if (me == null || rule == null || !known) return@combine null
                val at = clock.now()
                val day = CoupleDay.today(at, rule)
                HomeSongsUi(
                    people = who,
                    theirs = ours.songs.firstOrNull { it.day == day && it.sharedBy != me },
                    mine = SongRules.pickOf(ours.songs, me, day),
                    nextPick = Duration.between(at, CoupleDay.nextStart(at, rule)),
                    theirMoment = ours.moments.firstOrNull { it.userId != me },
                    myMoment = ours.moments.firstOrNull { it.userId == me },
                    spotify = heard.here,
                    listening = heard.listening?.takeIf { it.shows(at) },
                    iShow = heard.iShow,
                    hint = now.hint,
                    added = now.added,
                    busy = now.busy,
                    todayError = now.todayError,
                    momentError = now.momentError,
                    now = at,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

        fun onStart() {
            viewModelScope.launch {
                songs.refresh()
                doing.update { it.copy(asked = true) }
            }
            viewModelScope.launch { accounts.refresh() }
        }

        fun react(reaction: SongReaction?) {
            val song = state.value?.theirs ?: return
            viewModelScope.launch {
                val error = songs.react(song.id, reaction).errorOrNull()
                doing.update { it.copy(todayError = error) }
            }
        }

        /** "Add current Spotify song": one tap when something plays, else the sheet that says what is missing. */
        fun addCurrent() {
            val now = state.value ?: return
            val song = now.current
            when {
                song != null && song.playing -> put(song)
                now.spotify.heard -> doing.update { it.copy(hint = SpotifyHint.Quiet) }
                else -> doing.update { it.copy(hint = SpotifyHint.Setup) }
            }
        }

        /** The last song, although Spotify is quiet. */
        fun addAnyway() {
            state.value?.current?.let(::put)
        }

        fun closeHint() = doing.update { it.copy(hint = null) }

        private fun put(song: CurrentSong) {
            if (doing.value.busy) return
            val previous = state.value?.myMoment
            doing.update { it.copy(busy = true, hint = null, momentError = null) }
            viewModelScope.launch {
                val error = songs.addCurrent(song).errorOrNull()
                doing.update {
                    val added = if (error == null) JustAdded(song, previous) else null
                    it.copy(busy = false, momentError = error, added = added)
                }
                if (error == null) forgetUndoSoon()
            }
        }

        private fun forgetUndoSoon() {
            undo?.cancel()
            undo =
                viewModelScope.launch {
                    delay(undoMs)
                    doing.update { it.copy(added = null) }
                }
        }

        fun undo() {
            val added = doing.value.added ?: return
            undo?.cancel()
            doing.update { it.copy(added = null) }
            moment { songs.restoreMoment(added.previous) }
        }

        /** Keeps my partner's song in Our songs, under their name. */
        fun keep(onKept: () -> Unit) {
            val theirs = state.value?.theirMoment ?: return
            moment(onKept) { songs.keepMoment(theirs.userId) }
        }

        /** The line under my song; the song and its time stay. */
        fun setLine(
            note: String,
            onDone: () -> Unit,
        ) {
            viewModelScope.launch {
                val mine = songs.moments.first().firstOrNull { it.userId == state.value?.people?.myId } ?: return@launch
                val line = note.trim().takeIf { it.isNotEmpty() }
                moment(onDone) { songs.restoreMoment(mine.copy(note = line)) }
            }
        }

        fun takeOff(onDone: () -> Unit) = moment(onDone) { songs.clearMoment() }

        private fun moment(
            onDone: () -> Unit = {},
            call: suspend () -> Outcome<Unit>,
        ) {
            if (doing.value.busy) return
            doing.update { it.copy(busy = true, momentError = null) }
            viewModelScope.launch {
                val error = call().errorOrNull()
                doing.update { it.copy(busy = false, momentError = error) }
                if (error == null) onDone()
            }
        }

        private fun Outcome<Unit>.errorOrNull(): ShareError? = (this as? Outcome.Failure)?.error?.let(::shareError)

        private companion object {
            /** "just now" lasts a minute, so the cards look at the clock twice in one. */
            const val TICK_MS = 30_000L
            const val UNDO_MS = 8_000L
        }
    }
