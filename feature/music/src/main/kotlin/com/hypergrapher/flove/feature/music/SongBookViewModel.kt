package com.hypergrapher.flove.feature.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.data.ApplicationScope
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.PlaybackController
import com.hypergrapher.flove.core.data.SongsRepository
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.ui.songs.SongBook
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Our songs for every screen that names one, and the songs that start with a memory or a letter. */
@HiltViewModel
class SongBookViewModel
    @Inject
    constructor(
        songs: SongsRepository,
        couples: CoupleRepository,
        private val controller: PlaybackController,
        // the pause has to happen although the page, or all of Flove's screens, are gone
        @ApplicationScope private val scope: CoroutineScope,
    ) : ViewModel() {
        private var starting: Job? = null

        val book: StateFlow<SongBook> =
            combine(songs.allSongs, couples.observe()) { all, couple ->
                book().copy(songs = all.associateBy { it.id }, ourSongId = couple?.couple?.ourSongId)
            }.stateIn(viewModelScope, SharingStarted.Eagerly, book())

        private fun book() = SongBook(onMoment = ::open, onMomentOver = ::close)

        private fun open(song: PlayableSong) {
            starting = scope.launch { started = song.takeIf { controller.startWithMoment(it) } }
        }

        private var started: PlayableSong? = null

        private fun close(song: PlayableSong) {
            val pending = starting
            scope.launch {
                pending?.join()
                if (started?.ref == song.ref) {
                    started = null
                    controller.endWithMoment(song)
                }
            }
        }
    }
