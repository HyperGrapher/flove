package com.hypergrapher.flove.core.data

import android.content.Context
import android.media.AudioManager
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.model.music.SongClip
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SpotifyPlayer
import com.hypergrapher.flove.core.model.music.SpotifyProblem
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Songs that Flove must not name right now, because one of us is guessing them: they are neither "the current song" nor
 * what a player shows, although Spotify plays them (docs/design/14-music.md 6.2).
 */
@Singleton
class SecretSongs
    @Inject
    constructor() {
        private val byRound = MutableStateFlow<Map<String, Set<SongRef>>>(emptyMap())
        val refs: Flow<Set<SongRef>> = byRound.map { it.values.flatten().toSet() }.distinctUntilChanged()

        fun hide(
            roundId: String,
            ref: SongRef,
        ) = byRound.update { it + (roundId to it[roundId].orEmpty() + ref) }

        /** The title of this round is out. */
        fun reveal(roundId: String) = byRound.update { it - roundId }
    }

/** The phone's media volume, for the moment between the start of a song and the start of its clip. */
interface MediaSound {
    /** Silent from now on; answers with the volume to go back to, or null when nothing was changed. */
    fun mute(): Int?

    fun restore(volume: Int)
}

class DeviceMediaSound
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : MediaSound {
        private val audio get() = context.getSystemService(AudioManager::class.java)

        // "Do not disturb" may forbid it; then the first second is heard, and that is all
        override fun mute(): Int? {
            val volume = audio?.getStreamVolume(AudioManager.STREAM_MUSIC)?.takeIf { it > 0 } ?: return null
            return volume.takeIf { set(0) }
        }

        override fun restore(volume: Int) {
            // somebody pressed a volume key meanwhile: theirs counts
            if (audio?.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) set(volume)
        }

        private fun set(volume: Int): Boolean =
            runCatching { audio?.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0) }.isSuccess
    }

/** What a clip does right now. */
data class ClipPlayback(
    val id: String? = null,
    val loading: Boolean = false,
    /** 0 to 1 of the clip. */
    val progress: Float = 0f,
    /** Why the last try didn't play. */
    val problem: PlayResult? = null,
) {
    fun isOn(which: String) = id == which && problem == null
}

/**
 * Plays some seconds of a song in Spotify (docs/design/14-music.md 6.2): start, jump, and pause when Spotify's own
 * position reaches the end. Until the jump is done the phone is silent, so the beginning of the song gives nothing
 * away.
 */
@Singleton
class ClipPlayer
    @Inject
    constructor(
        private val remote: SpotifyRemote,
        private val controller: PlaybackController,
        private val secrets: SecretSongs,
        private val sound: MediaSound,
        private val clock: Clock,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        private val _state = MutableStateFlow(ClipPlayback())
        val state: StateFlow<ClipPlayback> = _state.asStateFlow()
        private var job: Job? = null

        /**
         * Plays the clip that [find] knows, or stops it when it is the one that plays. A [secret] song is not named
         * anywhere in Flove until [SecretSongs.reveal].
         */
        fun toggle(
            id: String,
            secret: Boolean = false,
            find: suspend () -> SongClip?,
        ) {
            val on = _state.value.isOn(id)
            val before = job
            _state.value = if (on) ClipPlayback() else ClipPlayback(id, loading = true)
            job =
                scope.launch {
                    before?.cancelAndJoin()
                    if (!on) run(id, secret, find)
                }
        }

        fun stop() {
            job?.cancel()
            job = null
            _state.value = ClipPlayback()
        }

        /** A word of a clip that was stopped meanwhile doesn't count. */
        private suspend fun show(state: ClipPlayback) {
            if (currentCoroutineContext().isActive) _state.value = state
        }

        private suspend fun run(
            id: String,
            secret: Boolean,
            find: suspend () -> SongClip?,
        ) {
            val problem = controller.whyNot()
            val clip = if (problem == null) find() else null
            if (clip == null) {
                show(ClipPlayback(id, problem = problem ?: NOT_FOUND))
                return
            }
            controller.letGo()
            if (secret) secrets.hide(id, clip.ref)
            var started = false
            try {
                val from = begin(id, clip, secret)
                if (from == null) {
                    show(ClipPlayback(id, problem = NOT_FOUND))
                    return
                }
                started = true
                follow(id, clip, from)
            } finally {
                // also when the page was left in the middle of it
                if (started || remote.player.value?.ref == clip.ref) withContext(NonCancellable) { remote.pause() }
            }
            show(ClipPlayback())
        }

        /** Starts the song at its clip. Answers with the moment the clip began, or null when Spotify didn't. */
        private suspend fun begin(
            id: String,
            clip: SongClip,
            secret: Boolean,
        ): Instant? {
            val volume = if (clip.startMs > 0) sound.mute() else null
            return try {
                val asked = clock.now()
                val old = remote.player.value?.ref
                val playing =
                    if (!remote.play(clip.ref)) {
                        null
                    } else {
                        // Spotify may play another release of the same song, under another id
                        wait(START_MS) { it.playing && !it.at.isBefore(asked) && (it.ref == clip.ref || it.ref != old) }
                    }
                if (secret) playing?.ref?.let { secrets.hide(id, it) }
                when {
                    playing == null -> null
                    clip.startMs == 0L -> clock.now().minusMillis(playing.positionAt(clock.now()))
                    else -> jump(clip.startMs)
                }
            } finally {
                volume?.let(sound::restore)
            }
        }

        private suspend fun jump(startMs: Long): Instant {
            val asked = clock.now()
            remote.seekTo(startMs)
            val there = wait(SEEK_MS) { !it.at.isBefore(asked) && it.positionMs >= startMs - NEAR_MS }
            val now = clock.now()
            // no word from Spotify: the clip is taken to begin now
            return if (there == null) now else now.minusMillis((there.positionAt(now) - startMs).coerceAtLeast(0))
        }

        private suspend fun wait(
            atMost: Long,
            until: (SpotifyPlayer) -> Boolean,
        ): SpotifyPlayer? = withTimeoutOrNull(atMost) { remote.player.first { it != null && until(it) } }

        /** Until the clip is over, or somebody paused or changed the song in Spotify itself. */
        private suspend fun follow(
            id: String,
            clip: SongClip,
            from: Instant,
        ) {
            val song = remote.player.value?.ref
            while (true) {
                val player = remote.player.value
                val gone = Duration.between(from, clock.now()).toMillis()
                val share = gone.toFloat() / clip.lengthMs
                val stillOurs = player != null && player.playing && player.ref == song
                if (share >= 1f || !stillOurs) return
                show(ClipPlayback(id, progress = share.coerceIn(0f, 1f)))
                delay(STEP_MS)
            }
        }

        private companion object {
            const val START_MS = 8_000L
            const val SEEK_MS = 2_500L
            const val NEAR_MS = 600L
            const val STEP_MS = 40L
            val NOT_FOUND = PlayResult.Failed(SpotifyProblem.Failed)
        }
    }

@Module
@InstallIn(SingletonComponent::class)
interface ClipPlayerModule {
    @Binds
    fun sound(impl: DeviceMediaSound): MediaSound
}
