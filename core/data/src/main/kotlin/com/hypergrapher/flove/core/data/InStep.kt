package com.hypergrapher.flove.core.data

import android.content.Context
import android.media.AudioManager
import androidx.core.content.getSystemService
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.model.music.ListenSession
import com.hypergrapher.flove.core.model.music.ListenState
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.PlaybackRules
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SpotifyDid
import com.hypergrapher.flove.core.model.music.SpotifyPlayer
import com.hypergrapher.flove.core.model.music.SpotifyProblem
import com.hypergrapher.flove.core.model.music.StepMove
import com.hypergrapher.flove.core.model.music.StepRules
import com.hypergrapher.flove.core.model.music.playable
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** Whether something else on this phone needs the ears right now, like a call. */
fun interface OtherSound {
    /** Called after Spotify stopped by itself: was it for a call or another app? */
    suspend fun tookOver(): Boolean
}

class DeviceOtherSound
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : OtherSound {
        @Suppress("ReturnCount") // every look may already know
        override suspend fun tookOver(): Boolean {
            val audio = context.getSystemService(AudioManager::class.java) ?: return false
            if (audio.mode != AudioManager.MODE_NORMAL) return true
            // the end of Spotify's own sound is reported a little late, so another app has to keep playing
            repeat(LOOKS) {
                delay(LOOK_MS)
                if (audio.mode != AudioManager.MODE_NORMAL) return true
                if (!audio.isMusicActive) return false
            }
            return true
        }

        private companion object {
            const val LOOKS = 3
            const val LOOK_MS = 500L
        }
    }

data class StepState(
    /** The song is on its way into my Spotify. */
    val loading: Boolean = false,
    /** A call or another app has my ears; my partner hears on. */
    val held: Boolean = false,
    /** Why my Spotify doesn't play along. */
    val problem: PlayResult? = null,
)

/**
 * Keeps this phone's Spotify where the session says it should be, and tells the session what a person did in Spotify
 * itself (docs/design/14-music.md 8). Everything happens one after the other in one loop.
 */
@Singleton
class InStep
    @Inject
    constructor(
        private val together: ListenTogether,
        private val remote: SpotifyRemote,
        private val controller: PlaybackController,
        private val clips: ClipPlayer,
        private val sound: MediaSound,
        private val others: OtherSound,
        private val time: ServerClock,
        private val clock: Clock,
        private val foreground: ForegroundState,
        @ApplicationScope scope: CoroutineScope,
    ) {
        private val _state = MutableStateFlow(StepState())
        val state: StateFlow<StepState> = _state.asStateFlow()

        /** What this phone did for the session so far. */
        private class Course {
            var loaded: String? = null
            var seen: SpotifyPlayer? = null

            /** The change that was followed. */
            var followed: Pair<Int, Instant>? = null
            var seekAt: Instant = Instant.EPOCH

            /** Until then Spotify's words are an echo of what Flove asked for. */
            var echoUntil: Instant = Instant.EPOCH
            var throughSeq: Int? = null
        }

        private var course = Course()
        private val wake = Channel<Unit>(Channel.CONFLATED)

        init {
            scope.launch {
                combine(together.listening, foreground.isForeground) { on, front -> on && front }
                    .distinctUntilChanged()
                    .collectLatest { on -> if (on) run() else _state.value = StepState() }
            }
        }

        /** After a call, or after Spotify didn't want to: once more. */
        fun again() {
            course = Course()
            _state.value = StepState()
            wake.trySend(Unit)
        }

        private suspend fun run(): Unit =
            coroutineScope {
                course = Course()
                launch { merge(together.state, remote.player).collect { wake.trySend(Unit) } }
                while (true) {
                    step()
                    withTimeoutOrNull(TICK_MS) { wake.receive() }
                }
            }

        private suspend fun step() {
            val session = together.state.value?.takeIf { it.joined } ?: return
            // a clip of Guess the song has Spotify for some seconds; then our song starts again
            if (clips.state.value.id != null) {
                course.loaded = null
                return
            }
            if (session.isThrough(time.now(), remote.player.value?.lengthMs)) {
                if (course.throughSeq != session.seq) {
                    course.throughSeq = session.seq
                    together.next(session.seq)
                }
                return
            }
            when {
                course.loaded != session.song.id -> load(session)
                _state.value.problem != null -> Unit
                _state.value.held -> if (remote.player.value?.playing == true) again()
                else -> remote.player.value?.let { follow(session, it) }
            }
        }

        /** Gets the song into Spotify, silently as long as it isn't to be heard yet. */
        private suspend fun load(session: ListenSession) {
            _state.value = StepState(loading = true)
            val course = course
            val song = session.song.playable
            val problem = controller.whyNot()
            val ref = song.spotifyRef
            val there = remote.player.value?.let { it.playing && PlaybackRules.same(song, it) } == true
            val works =
                when {
                    problem != null || ref == null -> false
                    there && session.playing -> true
                    else -> begin(song, ref, silent = !session.playing, positionMs = session.positionMs)
                }
            controller.letGo()
            course.loaded = session.song.id
            course.seen = remote.player.value
            course.followed = null
            echo()
            _state.value =
                StepState(problem = problem ?: PlayResult.Failed(SpotifyProblem.Failed).takeIf { !works })
            if (works && session.state == ListenState.Waiting) together.ready(session.seq)
        }

        private suspend fun begin(
            song: PlayableSong,
            ref: SongRef,
            silent: Boolean,
            positionMs: Long,
        ): Boolean {
            val volume = if (silent) sound.mute() else null
            return try {
                val asked = clock.now()
                val on =
                    remote.play(ref) &&
                        wait(START_MS) { it.playing && !it.at.isBefore(asked) && PlaybackRules.same(song, it) }
                if (on && silent) {
                    remote.pause()
                    wait(ANSWER_MS) { !it.playing }
                    remote.seekTo(positionMs)
                }
                on
            } finally {
                volume?.let(sound::restore)
            }
        }

        private suspend fun follow(
            session: ListenSession,
            player: SpotifyPlayer,
        ) {
            if (session.state != ListenState.On) return
            val change = session.seq to session.changedAt
            val before = course.seen
            course.seen = player
            val own = clock.now().isBefore(course.echoUntil) || course.followed != change
            if (!own && player != before && tellWhatTheyDid(session, before, player)) return

            val now = time.now()
            val early = Duration.between(now, session.changedAt).toMillis()
            if (session.playing && early > 0) {
                // both begin at this moment
                delay(early.coerceAtMost(TICK_MS))
                wake.trySend(Unit)
                return
            }
            val settled = course.followed == change
            val since = Duration.between(course.seekAt, clock.now())
            when (val move = StepRules.move(session, player, now, clock.now(), settled, since)) {
                StepMove.Stay -> {
                    course.followed = change
                }

                StepMove.Resume -> {
                    echo()
                    remote.resume()
                    wait(ANSWER_MS) { it.playing }
                }

                StepMove.Pause -> {
                    echo()
                    remote.pause()
                    wait(ANSWER_MS) { !it.playing }
                }

                is StepMove.Seek -> {
                    echo()
                    course.seekAt = clock.now()
                    val asked = clock.now()
                    remote.seekTo(move.positionMs)
                    wait(ANSWER_MS) { !it.at.isBefore(asked) }
                    course.followed = change
                }
            }
            course.seen = remote.player.value
        }

        /** Pause, play, a jump or another song in Spotify itself count like the buttons of Flove. */
        private suspend fun tellWhatTheyDid(
            session: ListenSession,
            before: SpotifyPlayer?,
            player: SpotifyPlayer,
        ): Boolean {
            when (val did = StepRules.noticed(session, before, player)) {
                null -> {
                    return false
                }

                is SpotifyDid.Played -> {
                    together.play(did.positionMs)
                }

                is SpotifyDid.Jumped -> {
                    together.seekTo(did.positionMs)
                }

                is SpotifyDid.Paused -> {
                    if (others.tookOver()) {
                        _state.value = StepState(held = true)
                    } else {
                        together.pause(did.positionMs)
                    }
                }

                SpotifyDid.OtherSong -> {
                    otherSong(session, player)
                }
            }
            return true
        }

        private suspend fun otherSong(
            session: ListenSession,
            player: SpotifyPlayer,
        ) {
            // chosen in Flove, or else in Spotify; an advert or a podcast is nobody's choice
            val chosen =
                controller.state.value.song
                    ?: player.ref?.takeIf { session.queue.isEmpty() }?.let {
                        PlayableSong(it, player.title, player.artist)
                    }
            when {
                chosen != null -> together.invite(chosen)
                player.ref != null -> together.next(session.seq)
            }
        }

        private fun echo() {
            course.echoUntil = clock.now().plusMillis(ECHO_MS)
        }

        private suspend fun wait(
            atMost: Long,
            until: (SpotifyPlayer) -> Boolean,
        ): Boolean = withTimeoutOrNull(atMost) { remote.player.first { it != null && until(it) } } != null

        private companion object {
            const val TICK_MS = 500L
            const val START_MS = 8_000L
            const val ANSWER_MS = 1_500L
            const val ECHO_MS = 1_500L
        }
    }

@Module
@InstallIn(SingletonComponent::class)
interface InStepModule {
    @Binds
    fun otherSound(impl: DeviceOtherSound): OtherSound
}
