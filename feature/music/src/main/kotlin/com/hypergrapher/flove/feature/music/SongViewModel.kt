package com.hypergrapher.flove.feature.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.HumPlayback
import com.hypergrapher.flove.core.data.HumPlayer
import com.hypergrapher.flove.core.data.SongsRepository
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

data class SongUi(
    val people: SongPeople = SongPeople(),
    val song: Song? = null,
    /** The song isn't there any more. */
    val gone: Boolean = false,
    val busy: Boolean = false,
    val error: ShareError? = null,
    val now: Instant = Instant.EPOCH,
    val humming: HumPlayback = HumPlayback(),
) {
    val isHum: Boolean get() = song?.ref?.service == SongService.Hum

    val mine: Boolean get() = song != null && song.sharedBy == people.myId

    /** My partner's reaction to my song. */
    val theirReaction: SongReaction?
        get() =
            song
                ?.reactions
                ?.entries
                ?.firstOrNull { it.key != people.myId }
                ?.value
    val myReaction: SongReaction? get() = people.myId?.let { song?.reactions?.get(it) }

    /** Where my partner's clock says something else at that moment. */
    val otherZone: ZoneId?
        get() =
            people.partnerZone?.takeIf { zone ->
                val at = song?.createdAt ?: return@takeIf false
                zone.rules.getOffset(at) != ZoneId.systemDefault().rules.getOffset(at)
            }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SongViewModel
    @Inject
    constructor(
        private val songs: SongsRepository,
        people: SongPeopleSource,
        private val clock: Clock,
        private val hums: HumPlayer,
    ) : ViewModel() {
        private data class Doing(
            val busy: Boolean = false,
            val error: ShareError? = null,
            val removed: Boolean = false,
            val looked: Boolean = false,
        )

        private val id = MutableStateFlow<String?>(null)
        private val doing = MutableStateFlow(Doing())

        val state: StateFlow<SongUi> =
            id
                .filterNotNull()
                .flatMapLatest { songId ->
                    combine(songs.songs, people.people, doing, hums.state) { all, who, now, humming ->
                        val song = all.firstOrNull { it.id == songId }
                        SongUi(
                            people = who,
                            song = song,
                            gone = now.removed || (song == null && now.looked),
                            busy = now.busy,
                            error = now.error,
                            now = clock.now(),
                            humming = humming,
                        )
                    }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SongUi())

        /** The page opened: the list is fetched, and an old name or cover is looked up again. */
        fun start(songId: String) {
            if (id.value == songId) return
            id.value = songId
            viewModelScope.launch {
                val fetched = songs.refresh() is Outcome.Success
                doing.update { it.copy(looked = fetched) }
                state.value.song?.let { songs.freshen(it) }
            }
        }

        /** Plays or stops the voice of a kept hum. */
        fun listen() {
            val song = state.value.song ?: return
            song.hum?.let { hums.toggle(song.id, it.path) }
        }

        fun onStop() = hums.stop()

        fun react(reaction: SongReaction?) = act { songs.react(it.id, reaction) }

        /** Our song, or not any more; both of us may say so. */
        fun makeOurs(
            ours: Boolean,
            onDone: () -> Unit,
        ) = act(onDone) { songs.setOurSong(it.id.takeIf { ours }) }

        fun rename(
            title: String,
            artist: String,
            onDone: () -> Unit,
        ) = act(onDone) { song ->
            songs.edit(
                song.id,
                title.trim().takeIf { it.isNotEmpty() },
                artist.trim().takeIf { it.isNotEmpty() },
                song.note,
            )
        }

        fun remove(onDone: () -> Unit) =
            act(
                {
                    doing.update { it.copy(removed = true) }
                    onDone()
                },
            ) { songs.delete(it.id) }

        private fun act(
            onDone: () -> Unit = {},
            call: suspend (Song) -> Outcome<Unit>,
        ) {
            val song = state.value.song ?: return
            if (doing.value.busy) return
            doing.update { it.copy(busy = true, error = null) }
            viewModelScope.launch {
                val error = (call(song) as? Outcome.Failure)?.error
                doing.update { it.copy(busy = false, error = error?.let(::shareError)) }
                if (error == null) onDone()
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
