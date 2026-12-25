package com.hypergrapher.flove.feature.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.data.PlayResult
import com.hypergrapher.flove.core.data.PlaybackController
import com.hypergrapher.flove.core.model.music.Listening
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.Playback
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SpotifyProblem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What stands over the screens because of Spotify. */
sealed interface PlayerSheet {
    /** "Connect Spotify"; [then] starts by itself after the yes. */
    data class Connect(
        val then: List<PlayableSong> = emptyList(),
        val hasInstead: Boolean = false,
    ) : PlayerSheet

    /** Spotify has a song that may be this one. */
    data class Same(
        val song: PlayableSong,
    ) : PlayerSheet

    /** Spotify didn't do it. */
    data class Trouble(
        val problem: SpotifyProblem,
    ) : PlayerSheet

    /** The song has to be opened in Spotify or in the browser. */
    data class Open(
        val song: SongRef,
    ) : PlayerSheet
}

data class SongPlayerUi(
    val playback: Playback = Playback(),
    val starting: SongRef? = null,
    val connecting: Boolean = false,
    val sheet: PlayerSheet? = null,
    val connectProblem: SpotifyProblem? = null,
)

/** The app's one remote, for the play buttons, the mini player and Settings (docs/design/14-music.md 5.6). */
@HiltViewModel
class SongPlayerViewModel
    @Inject
    constructor(
        private val controller: PlaybackController,
    ) : ViewModel() {
        private val doing = MutableStateFlow(SongPlayerUi())

        val state: StateFlow<SongPlayerUi> =
            combine(controller.state, doing) { playback, now -> now.copy(playback = playback) }
                .stateIn(viewModelScope, SharingStarted.Eagerly, SongPlayerUi(controller.state.value))

        fun play(song: PlayableSong) = start(listOf(song)) { controller.play(song) }

        fun playAll(songs: List<PlayableSong>) = start(songs) { controller.playAll(songs) }

        fun join(listening: Listening) =
            start(listOf(PlayableSong(listening.song.ref, track = listening.song.track))) { controller.join(listening) }

        /** "Is this the same song?" */
        fun answerSame(
            song: PlayableSong,
            same: Boolean,
        ) {
            closeSheet()
            start(listOf(song)) { controller.answerSame(song, same) }
        }

        private fun start(
            songs: List<PlayableSong>,
            call: suspend () -> PlayResult,
        ) {
            if (songs.isEmpty() || doing.value.starting != null) return
            doing.update { it.copy(starting = songs.first().ref) }
            viewModelScope.launch {
                val sheet =
                    when (val result = call()) {
                        PlayResult.Started -> null
                        PlayResult.ConnectFirst -> PlayerSheet.Connect(songs)
                        is PlayResult.AskSame -> PlayerSheet.Same(result.song)
                        PlayResult.OpenIt -> PlayerSheet.Open(songs.first().ref)
                        is PlayResult.Failed -> PlayerSheet.Trouble(result.problem)
                    }
                doing.update { it.copy(starting = null, sheet = sheet, connectProblem = null) }
            }
        }

        fun offerConnect(hasInstead: Boolean) =
            doing.update { it.copy(sheet = PlayerSheet.Connect(hasInstead = hasInstead), connectProblem = null) }

        fun closeSheet() = doing.update { it.copy(sheet = null, connectProblem = null) }

        /** Spotify asks the person; afterwards the song they wanted starts. */
        fun connect() {
            if (doing.value.connecting) return
            doing.update { it.copy(connecting = true, connectProblem = null) }
            viewModelScope.launch {
                val problem = controller.connect()
                val wanted = (doing.value.sheet as? PlayerSheet.Connect)?.then.orEmpty()
                doing.update {
                    it.copy(
                        connecting = false,
                        connectProblem = problem,
                        sheet = if (problem == null) null else it.sheet,
                    )
                }
                if (problem == null && wanted.isNotEmpty()) playAll(wanted)
            }
        }

        /** The switch in Settings. */
        fun switch(on: Boolean) {
            if (on) {
                connect()
            } else {
                doing.update { it.copy(connectProblem = null) }
                viewModelScope.launch { controller.disconnect() }
            }
        }

        fun toggle() = tell { controller.toggle() }

        fun seekTo(positionMs: Long) = tell { controller.seekTo(positionMs) }

        fun next() = tell { controller.next() }

        fun previous() = tell { controller.previous() }

        fun closeBar() = controller.closeBar()

        private fun tell(what: suspend () -> Boolean) {
            viewModelScope.launch {
                if (!what()) doing.update { it.copy(sheet = PlayerSheet.Trouble(SpotifyProblem.Failed)) }
            }
        }
    }
