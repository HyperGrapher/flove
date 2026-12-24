package com.hypergrapher.flove

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.data.SongsRepository
import com.hypergrapher.flove.core.datastore.PendingSong
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * A song that a music app shared to Flove. It waits on the phone, like an invite code, until somebody is signed in and
 * has a partner to send it to (docs/design/14-music.md 5.1).
 */
@HiltViewModel
class SharedSongViewModel
    @Inject
    constructor(
        private val songs: SongsRepository,
    ) : ViewModel() {
        val pending: StateFlow<PendingSong?> =
            songs.pending.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

        fun remember(song: PendingSong) {
            viewModelScope.launch { songs.setPending(song) }
        }

        /** The share sheet has it now. */
        fun taken() {
            viewModelScope.launch { songs.setPending(null) }
        }
    }
