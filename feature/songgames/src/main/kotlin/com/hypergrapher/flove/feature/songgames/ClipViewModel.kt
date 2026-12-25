package com.hypergrapher.flove.feature.songgames

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.ClipPlayback
import com.hypergrapher.flove.core.data.ClipPlayer
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.data.PlaybackController
import com.hypergrapher.flove.core.data.RoundsRepository
import com.hypergrapher.flove.core.data.SongsRepository
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.music.ChosenSong
import com.hypergrapher.flove.core.model.music.ClipDraft
import com.hypergrapher.flove.core.model.music.ClipRules
import com.hypergrapher.flove.core.model.music.HumRules
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.SongClip
import com.hypergrapher.flove.core.model.music.SongPick
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.playable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/** What stands in the way of a clip of the chosen song. */
enum class ClipBlock {
    /** Spotify doesn't have this song. */
    NoSong,

    /** Spotify was never connected on this phone. */
    Connect,

    /** No Spotify Premium, or no Spotify, on this phone. */
    Me,

    /** The same on my partner's side. */
    Partner,
}

enum class ClipNotice { Offline, Failed, Limit }

data class ClipUi(
    val people: GamePeople = GamePeople(),
    val song: PlayableSong? = null,
    /** Its Spotify version is being looked for. */
    val looking: Boolean = false,
    /** How long the song is; null until Spotify has said so. */
    val songMs: Long? = null,
    val startMs: Long = 0,
    val lengthMs: Long = ClipRules.LENGTHS[1],
    val hint: String = "",
    val playback: ClipPlayback = ClipPlayback(),
    val way: PlayWay = PlayWay.Here,
    /** Null while nothing is known about my partner's Spotify. */
    val partnerCanPlay: Boolean? = null,
    val sending: Boolean = false,
    val notice: ClipNotice? = null,
) {
    /** What Spotify plays; also a version that is only probably the same song, since I listen before I send. */
    val version: SongRef?
        get() = song?.let { it.spotifyRef ?: it.track?.spotify?.ref }

    val block: ClipBlock?
        get() =
            when {
                song == null || looking -> null
                version == null -> ClipBlock.NoSong
                way == PlayWay.InSpotify || way == PlayWay.InBrowser -> ClipBlock.Me
                partnerCanPlay == false -> ClipBlock.Partner
                way == PlayWay.Connect -> ClipBlock.Connect
                else -> null
            }

    val canSend: Boolean get() = song != null && !looking && block == null && partnerCanPlay != null
}

/** Picks a song and the seconds of it (docs/design/14-music.md 6.2). */
@HiltViewModel
class ClipViewModel
    @Inject
    constructor(
        private val songs: SongsRepository,
        private val rounds: RoundsRepository,
        private val clips: ClipPlayer,
        private val playback: PlaybackController,
        people: GamePeopleSource,
    ) : ViewModel() {
        private data class Draft(
            val song: PlayableSong? = null,
            val looking: Boolean = false,
            val songMs: Long? = null,
            val startMs: Long = 0,
            val lengthMs: Long = ClipRules.LENGTHS[1],
            val hint: String = "",
            val sending: Boolean = false,
            val notice: ClipNotice? = null,
        )

        private val draft = MutableStateFlow(Draft())
        private val id = UUID.randomUUID().toString()
        private var lookup: Job? = null

        val state: StateFlow<ClipUi> =
            combine(draft, people.people, rounds.list, playback.state, clips.state) { now, who, list, spotify, clip ->
                ClipUi(
                    people = who,
                    song = now.song,
                    looking = now.looking,
                    songMs = now.songMs,
                    startMs = now.startMs,
                    lengthMs = now.lengthMs,
                    hint = now.hint,
                    playback = clip,
                    way = spotify.way,
                    partnerCanPlay = list?.partnerCanPlay,
                    sending = now.sending,
                    notice = now.notice,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ClipUi())

        init {
            viewModelScope.launch {
                if (rounds.refresh() is Outcome.Failure && rounds.list.first() == null) {
                    draft.update { it.copy(notice = ClipNotice.Offline) }
                }
            }
            viewModelScope.launch {
                combine(playback.state, clips.state, ::Pair).collect { (spotify, clip) ->
                    val player = spotify.player ?: return@collect
                    // Spotify may play the same song under another id: during my clip it is this one all the same
                    val mine = player.ref == state.value.version || (clip.isOn(DRAFT) && !clip.loading)
                    if (mine && player.lengthMs > 0) learnLength(player.lengthMs)
                }
            }
        }

        private fun learnLength(ms: Long) =
            draft.update { it.copy(songMs = ms, startMs = ClipRules.start(it.startMs, it.lengthMs, ms)) }

        /** Read right after a choice, before the screen knows of it. */
        val hasSong: Boolean get() = draft.value.song != null

        fun choose(chosen: ChosenSong) {
            clips.stop()
            val song = PlayableSong(chosen.ref, chosen.ownTitle, chosen.ownArtist, chosen.track)
            draft.update { Draft(song = song, looking = true, lengthMs = it.lengthMs, hint = it.hint) }
            lookup?.cancel()
            lookup =
                viewModelScope.launch {
                    // a song of ours knows more about itself than the picker tells
                    val ours = (chosen.pick as? SongPick.Ours)?.songId
                    val known =
                        songs.allSongs
                            .first()
                            .firstOrNull { it.id == ours }
                            ?.playable() ?: song
                    val found = songs.withSpotify(known)
                    val length = found.track?.spotify?.durationMs ?: found.track?.durationMs
                    draft.update { it.copy(song = found, looking = false, songMs = it.songMs ?: length) }
                }
        }

        fun moveTo(startMs: Long) {
            clips.stop()
            draft.update { it.copy(startMs = ClipRules.start(startMs, it.lengthMs, it.songMs), notice = null) }
        }

        fun setLength(ms: Long) {
            clips.stop()
            draft.update { it.copy(lengthMs = ms, startMs = ClipRules.start(it.startMs, ms, it.songMs)) }
        }

        fun hint(text: String) = draft.update { it.copy(hint = text.take(HumRules.TEXT_MAX)) }

        fun listen() {
            val now = state.value
            val ref = now.version ?: return
            clips.toggle(DRAFT) { SongClip(ref.id, now.startMs, now.lengthMs) }
        }

        fun send(onSent: () -> Unit) {
            val now = state.value
            val ref = now.version ?: return
            if (!now.canSend || draft.value.sending) return
            clips.stop()
            draft.update { it.copy(sending = true, notice = null) }
            viewModelScope.launch {
                val song = now.song
                val answer =
                    rounds.sendClip(
                        ClipDraft(
                            id = id,
                            spotifyId = ref.id,
                            title = now.title().take(HumRules.TEXT_MAX),
                            artist = song?.artist?.take(HumRules.TEXT_MAX)?.ifBlank { null },
                            hint = now.hint.trim().ifEmpty { null },
                            startMs = now.startMs,
                            lengthMs = now.lengthMs,
                        ),
                    )
                draft.update { it.copy(sending = false, notice = notice(answer)) }
                if (answer is Outcome.Success) onSent()
            }
        }

        private fun ClipUi.title(): String =
            song?.title ?: song
                ?.track
                ?.spotify
                ?.title
                .orEmpty()

        private fun notice(answer: Outcome<*>): ClipNotice? {
            val error = (answer as? Outcome.Failure)?.error ?: return null
            return when (error) {
                FloveError.Network -> ClipNotice.Offline
                is FloveError.LimitReached -> ClipNotice.Limit
                else -> ClipNotice.Failed
            }
        }

        fun onStop() = clips.stop()

        override fun onCleared() = clips.stop()

        companion object {
            /** The clip that isn't a round yet, for the player. */
            const val DRAFT = "clip-draft"
        }
    }
