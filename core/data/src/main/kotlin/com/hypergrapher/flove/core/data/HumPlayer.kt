package com.hypergrapher.flove.core.data

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.hypergrapher.flove.core.common.FloveLog
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val STEP_MS = 50L

/** Plays one sound at a time; a fake in tests. */
interface HumSpeaker {
    /** [source] is a file of this phone or an https address. */
    fun play(
        source: String,
        events: Events,
    )

    /** Milliseconds, or null while nothing plays. */
    fun position(): Int?

    fun stop()

    interface Events {
        fun onStarted(durationMs: Int)

        fun onEnded()

        fun onFailed()
    }
}

class DeviceHumSpeaker
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : HumSpeaker {
        private var player: MediaPlayer? = null
        private var focus: ShortFocus? = null

        @Suppress("TooGenericExceptionCaught") // MediaPlayer throws IOException and IllegalStateException
        override fun play(
            source: String,
            events: HumSpeaker.Events,
        ) {
            stop()
            val held = ShortFocus(context, AudioAttributes.USAGE_MEDIA, events::onEnded)
            if (!held.take()) return events.onFailed()
            focus = held
            val made = MediaPlayer()
            player = made
            try {
                made.setAudioAttributes(
                    AudioAttributes
                        .Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                made.setDataSource(source)
                made.setOnPreparedListener {
                    it.start()
                    events.onStarted(it.duration)
                }
                made.setOnCompletionListener { events.onEnded() }
                made.setOnErrorListener { _, _, _ ->
                    events.onFailed()
                    true
                }
                made.prepareAsync()
            } catch (e: Exception) {
                FloveLog.w("hum", "not played: ${e.javaClass.simpleName}")
                events.onFailed()
            }
        }

        override fun position(): Int? =
            runCatching { player?.takeIf { it.isPlaying }?.currentPosition }.getOrNull()

        override fun stop() {
            runCatching { player?.release() }
            player = null
            focus?.give()
            focus = null
        }
    }

/** What sounds right now. [id] says whose drawing moves. */
data class HumPlayback(
    val id: String? = null,
    val loading: Boolean = false,
    /** 0 to 1. */
    val progress: Float = 0f,
    /** The last try didn't work; the tap on play tries again. */
    val failed: Boolean = false,
) {
    fun isOn(which: String) = id == which && !failed
}

/** Plays hums, from this phone while they are not sent and from a signed address afterwards. */
@Singleton
class HumPlayer
    @Inject
    constructor(
        private val speaker: HumSpeaker,
        private val urls: SignedUrls,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        private val _state = MutableStateFlow(HumPlayback())
        val state: StateFlow<HumPlayback> = _state.asStateFlow()
        private var job: Job? = null

        /** Starts the stored recording at [path], or stops it when it is the one that plays. */
        fun toggle(
            id: String,
            path: String,
        ) = toggle(id) { urls.hum(path) }

        fun toggle(
            id: String,
            file: File,
        ) = toggle(id) { file.path }

        private fun toggle(
            id: String,
            address: suspend () -> String?,
        ) {
            val on = _state.value.isOn(id)
            stop()
            if (on) return
            _state.value = HumPlayback(id, loading = true)
            job =
                scope.launch {
                    when (val source = address()) {
                        null -> fail(id)
                        else -> speaker.play(source, EventsOf(id))
                    }
                }
        }

        fun stop() {
            job?.cancel()
            job = null
            speaker.stop()
            _state.value = HumPlayback()
        }

        private fun fail(id: String) {
            speaker.stop()
            _state.value = HumPlayback(id, failed = true)
        }

        private inner class EventsOf(
            private val id: String,
        ) : HumSpeaker.Events {
            /** A sound that was stopped may still report. */
            private val current get() = _state.value.isOn(id)

            override fun onStarted(durationMs: Int) {
                if (!current) return
                _state.value = HumPlayback(id)
                job =
                    scope.launch {
                        while (current) {
                            delay(STEP_MS)
                            val at = speaker.position() ?: continue
                            if (current && durationMs > 0) {
                                _state.value = HumPlayback(id, progress = (at.toFloat() / durationMs).coerceIn(0f, 1f))
                            }
                        }
                    }
            }

            override fun onEnded() {
                if (current) stop()
            }

            override fun onFailed() {
                if (current) {
                    job?.cancel()
                    fail(id)
                }
            }
        }
    }

@Module
@InstallIn(SingletonComponent::class)
interface HumPlayerModule {
    @Binds
    fun speaker(impl: DeviceHumSpeaker): HumSpeaker
}
