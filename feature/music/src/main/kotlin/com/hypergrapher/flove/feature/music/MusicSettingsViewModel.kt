package com.hypergrapher.flove.feature.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.data.SongsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Settings, Music: what this phone does with songs. */
@HiltViewModel
class MusicSettingsViewModel
    @Inject
    constructor(
        private val songs: SongsRepository,
    ) : ViewModel() {
        /** "Play songs with memories and letters". */
        val moments: StateFlow<Boolean> =
            songs.playWithMoments.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

        fun playWithMoments(on: Boolean) {
            viewModelScope.launch { songs.setPlayWithMoments(on) }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
