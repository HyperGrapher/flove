package com.hypergrapher.flove.feature.songgames

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.data.HumPlayback
import com.hypergrapher.flove.core.data.HumPlayer
import com.hypergrapher.flove.core.data.HumRecorder
import com.hypergrapher.flove.core.data.HumRecording
import com.hypergrapher.flove.core.data.HumUploads
import com.hypergrapher.flove.core.data.RoundsRepository
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.music.ChosenSong
import com.hypergrapher.flove.core.model.music.HumDraft
import com.hypergrapher.flove.core.model.music.HumRules
import com.hypergrapher.flove.core.model.music.HumWeek
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/** What I typed about my hum. */
data class HumWords(
    val title: String = "",
    val artist: String = "",
    val hint: String = "",
    val sending: Boolean = false,
    /** The phone couldn't keep the recording. */
    val failed: Boolean = false,
)

data class HumRecordUi(
    val people: GamePeople = GamePeople(),
    val recording: HumRecording = HumRecording.Idle,
    val words: HumWords = HumWords(),
    val playback: HumPlayback = HumPlayback(),
    val week: HumWeek? = null,
    /** How many hums are still on their way. */
    val pending: Int = 0,
) {
    val full: Boolean get() = week?.limit?.let { week.used + pending >= it } == true
    val canSend: Boolean get() = recording is HumRecording.Done && words.title.isNotBlank() && !full
}

/** Records one hum and sends it (docs/design/14-music.md 6.1, 6.4). */
@HiltViewModel
class HumRecordViewModel
    @Inject
    constructor(
        private val recorder: HumRecorder,
        private val player: HumPlayer,
        private val uploads: HumUploads,
        private val rounds: RoundsRepository,
        people: GamePeopleSource,
    ) : ViewModel() {
        private val words = MutableStateFlow(HumWords())
        private var started = false

        val state: StateFlow<HumRecordUi> =
            combine(
                combine(recorder.state, player.state, ::Pair),
                words,
                people.people,
                rounds.list,
                uploads.pending,
            ) { (recording, playback), typed, who, list, pending ->
                HumRecordUi(who, recording, typed, playback, list?.week, pending.size)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HumRecordUi())

        /** The page opened, perhaps with a song that is known already. */
        fun start(
            title: String?,
            artist: String?,
        ) {
            if (started) return
            started = true
            words.update { it.copy(title = title.orEmpty(), artist = artist.orEmpty()) }
            viewModelScope.launch { rounds.refresh() }
        }

        fun record() {
            player.stop()
            recorder.start(viewModelScope)
        }

        fun stop() = recorder.stop()

        /** Once more from the start; what I typed stays. */
        fun again() {
            player.stop()
            recorder.discard()
        }

        fun listen() {
            val done = recorder.state.value as? HumRecording.Done ?: return
            player.toggle(DRAFT, done.file)
        }

        fun type(change: (HumWords) -> HumWords) =
            words.update {
                val typed = change(it)
                typed.copy(
                    title = typed.title.take(HumRules.TEXT_MAX),
                    artist = typed.artist.take(HumRules.TEXT_MAX),
                    hint = typed.hint.take(HumRules.TEXT_MAX),
                    failed = false,
                )
            }

        /** The song came from the search or Our songs. */
        fun choose(song: ChosenSong) = type { it.copy(title = song.title.orEmpty(), artist = song.artist.orEmpty()) }

        fun send(onSent: () -> Unit) {
            val now = state.value
            val done = now.recording as? HumRecording.Done ?: return
            if (!now.canSend || words.value.sending) return
            player.stop()
            words.update { it.copy(sending = true, failed = false) }
            val typed = words.value
            viewModelScope.launch {
                val kept =
                    uploads.send(
                        done.file,
                        HumDraft(
                            id = UUID.randomUUID().toString(),
                            title = typed.title.trim(),
                            artist = typed.artist.trim().ifEmpty { null },
                            hint = typed.hint.trim().ifEmpty { null },
                            durationMs = done.durationMs,
                            peaks = done.peaks,
                        ),
                    )
                words.update { it.copy(sending = false, failed = !kept) }
                if (kept) onSent()
            }
        }

        /** The page is not in front any more: nothing records or plays without being seen. */
        fun onStop() {
            recorder.stop()
            player.stop()
        }

        override fun onCleared() {
            player.stop()
            recorder.discard()
        }

        companion object {
            /** The recording that isn't a round yet, for the player. */
            const val DRAFT = "draft"
        }
    }
