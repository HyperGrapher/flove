package com.hypergrapher.flove.core.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import com.hypergrapher.flove.core.common.FloveLog
import com.hypergrapher.flove.core.model.music.HumRules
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
import java.util.UUID
import javax.inject.Inject

private const val TICK_MS = 80L
private const val CACHE_DIR = "hum-takes"
private const val SAMPLE_RATE = 44_100
private const val BIT_RATE = 64_000

/** The sound of this phone for one short recording or hum: other apps pause meanwhile and go on afterwards. */
internal class ShortFocus(
    context: Context,
    usage: Int,
    private val onLost: () -> Unit,
) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val request =
        AudioFocusRequest
            .Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            ).setOnAudioFocusChangeListener { change -> if (change < 0) onLost() }
            .build()

    fun take(): Boolean = audio?.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED

    fun give() {
        audio?.abandonAudioFocusRequest(request)
    }
}

/** The microphone; a fake in tests. */
interface HumMicrophone {
    /** False when it can't record now (another app has it, a call). [onInterrupted] is called when it has to end. */
    fun start(
        file: File,
        onInterrupted: () -> Unit,
    ): Boolean

    /** The loudest moment since the last question, 0 to 32767. */
    fun amplitude(): Int

    /** False when nothing usable was recorded. */
    fun stop(): Boolean
}

class DeviceMicrophone
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : HumMicrophone {
        private var recorder: MediaRecorder? = null
        private var focus: ShortFocus? = null

        @Suppress("TooGenericExceptionCaught") // MediaRecorder throws RuntimeException when the microphone is taken
        override fun start(
            file: File,
            onInterrupted: () -> Unit,
        ): Boolean {
            val held = ShortFocus(context, AudioAttributes.USAGE_MEDIA, onInterrupted)
            if (!held.take()) return false
            focus = held
            val made = newRecorder()
            recorder = made
            return try {
                made.setAudioSource(MediaRecorder.AudioSource.MIC)
                made.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                made.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                made.setAudioChannels(1)
                made.setAudioSamplingRate(SAMPLE_RATE)
                made.setAudioEncodingBitRate(BIT_RATE)
                made.setOutputFile(file.path)
                made.prepare()
                made.start()
                true
            } catch (e: Exception) {
                FloveLog.w("hum", "no recording: ${e.javaClass.simpleName}")
                release()
                false
            }
        }

        @Suppress("DEPRECATION") // the constructor without a context is the only one before Android 12
        private fun newRecorder() =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()

        override fun amplitude(): Int = runCatching { recorder?.maxAmplitude }.getOrNull() ?: 0

        override fun stop(): Boolean {
            // stop() throws when not a single frame was recorded
            val stopped = recorder != null && runCatching { recorder?.stop() }.isSuccess
            release()
            return stopped
        }

        private fun release() {
            runCatching { recorder?.release() }
            recorder = null
            focus?.give()
            focus = null
        }
    }

sealed interface HumRecording {
    data object Idle : HumRecording

    /** [levels] is how loud it was so far, one number per moment, 0 to 100. */
    data class Running(
        val elapsedMs: Int,
        val levels: List<Int>,
    ) : HumRecording

    data class Done(
        val file: File,
        val durationMs: Int,
        val peaks: List<Int>,
    ) : HumRecording

    /** Nothing came of it. */
    data class Failed(
        val tooShort: Boolean,
    ) : HumRecording
}

/**
 * Records up to ten seconds (docs/design/14-music.md 6.4). It ends by a tap, by time, when another app or a call takes
 * the sound, and when the page goes. One per page; the page calls [stop] when it leaves the foreground.
 */
class HumRecorder
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val microphone: HumMicrophone,
    ) {
        /** Milliseconds of a clock that only goes forward; tests use their own. */
        internal var now: () -> Long = SystemClock::elapsedRealtime

        private val _state = MutableStateFlow<HumRecording>(HumRecording.Idle)
        val state: StateFlow<HumRecording> = _state.asStateFlow()

        private var ticks: Job? = null
        private var file: File? = null
        private var startedAt = 0L

        /** Never changed in place: [stop] may read it while another moment arrives. */
        @Volatile private var levels = emptyList<Int>()

        fun start(scope: CoroutineScope) {
            if (_state.value is HumRecording.Running) return
            discard()
            val target = File(File(context.cacheDir, CACHE_DIR).apply { mkdirs() }, "${UUID.randomUUID()}.m4a")
            file = target
            if (!microphone.start(target) { stop() }) {
                target.delete()
                _state.value = HumRecording.Failed(tooShort = false)
                return
            }
            startedAt = now()
            _state.value = HumRecording.Running(0, emptyList())
            ticks =
                scope.launch {
                    while (true) {
                        delay(TICK_MS)
                        val elapsed = (now() - startedAt).toInt()
                        levels = levels + HumRules.level(microphone.amplitude())
                        if (elapsed >= HumRules.MAX_MS) break
                        _state.value = HumRecording.Running(elapsed, levels)
                    }
                    ticks = null
                    stop()
                }
        }

        /** Ends the recording and keeps it, unless it is too short to be a hum. */
        fun stop() {
            if (_state.value !is HumRecording.Running) return
            ticks?.cancel()
            ticks = null
            val elapsed = (now() - startedAt).toInt().coerceAtMost(HumRules.MAX_MS)
            val usable = microphone.stop()
            val recorded = file
            _state.value =
                if (usable && recorded != null && elapsed >= HumRules.MIN_MS) {
                    HumRecording.Done(recorded, elapsed, HumRules.peaks(levels))
                } else {
                    recorded?.delete()
                    HumRecording.Failed(tooShort = usable || elapsed < HumRules.MIN_MS)
                }
        }

        /** Throws the recording away, also one that is running. */
        fun discard() {
            if (_state.value is HumRecording.Running) microphone.stop()
            ticks?.cancel()
            ticks = null
            file?.delete()
            file = null
            levels = emptyList()
            _state.value = HumRecording.Idle
        }
    }

@Module
@InstallIn(SingletonComponent::class)
interface HumRecorderModule {
    @Binds
    fun microphone(impl: DeviceMicrophone): HumMicrophone
}
