package com.hypergrapher.flove.core.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.hypergrapher.flove.core.model.music.HumRules
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/** What the bot "hums": made on this phone, so no voice of anybody is in the app. */
fun interface DevTune {
    fun make(): Tune

    class Tune(
        val bytes: ByteArray,
        val durationMs: Int,
        val peaks: List<Int>,
    )
}

private const val RATE = 44_100
private const val BITS = 64_000
private const val NOTE_MS = 520
private const val LEVELS_PER_SECOND = 10

/** How strong the note itself and its two overtones are. */
private val OVERTONES = listOf(1.0, 0.33, 0.17)
private const val VOLUME = 0.45
private const val FADE = 0.12
private const val WAIT_US = 10_000L
private const val MICROS = 1_000_000L
private const val MIME = MediaFormat.MIMETYPE_AUDIO_AAC

/** E E F G G F E D C C: "Ode to Joy", 1824, so it belongs to nobody. */
private val NOTES = listOf(329.63, 329.63, 349.23, 392.0, 392.0, 349.23, 329.63, 293.66, 261.63, 261.63)

class DeviceDevTune
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : DevTune {
        override fun make(): DevTune.Tune {
            val samples = tune()
            val file = File(context.cacheDir, "dev-tune.m4a")
            try {
                encode(samples, file)
                return DevTune.Tune(file.readBytes(), NOTES.size * NOTE_MS, HumRules.peaks(levels(samples)))
            } finally {
                file.delete()
            }
        }

        /** Each note with two overtones and soft ends, so it sounds a little like humming. */
        private fun tune(): ShortArray {
            val length = RATE * NOTE_MS / MILLIS
            return ShortArray(length * NOTES.size) { i ->
                val at = (i % length).toDouble() / length
                val phase = 2 * PI * NOTES[i / length] * i / RATE
                val soft = min(1.0, min(at, 1 - at) / FADE)
                val wave = OVERTONES.withIndex().sumOf { (over, part) -> sin((over + 1) * phase) * part }
                (wave * soft * VOLUME * Short.MAX_VALUE).toInt().toShort()
            }
        }

        private fun levels(samples: ShortArray): List<Int> =
            samples
                .asIterable()
                .chunked(RATE / LEVELS_PER_SECOND) { part -> HumRules.level(part.maxOf { abs(it.toInt()) }) }

        private fun encode(
            samples: ShortArray,
            file: File,
        ) {
            val codec = MediaCodec.createEncoderByType(MIME)
            val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                val format =
                    MediaFormat.createAudioFormat(MIME, RATE, 1).apply {
                        setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                        setInteger(MediaFormat.KEY_BIT_RATE, BITS)
                    }
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                codec.start()
                drain(codec, muxer, Feed(samples))
            } finally {
                codec.release()
                muxer.release()
            }
        }

        private class Feed(
            private val samples: ShortArray,
        ) {
            private var at = 0
            var ended = false
                private set

            fun give(codec: MediaCodec) {
                val index = codec.dequeueInputBuffer(WAIT_US)
                if (index < 0) return
                val time = at * MICROS / RATE
                val buffer = checkNotNull(codec.getInputBuffer(index)).asShortBuffer()
                val count = min(buffer.remaining(), samples.size - at)
                buffer.put(samples, at, count)
                at += count
                ended = at == samples.size
                val flags = if (ended) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                codec.queueInputBuffer(index, 0, count * Short.SIZE_BYTES, time, flags)
            }
        }

        private fun drain(
            codec: MediaCodec,
            muxer: MediaMuxer,
            feed: Feed,
        ) {
            val info = MediaCodec.BufferInfo()
            var track = -1
            while (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM == 0) {
                if (!feed.ended) feed.give(codec)
                val index = codec.dequeueOutputBuffer(info, WAIT_US)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                }
                if (index < 0) continue
                val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                if (!config && info.size > 0) {
                    muxer.writeSampleData(track, checkNotNull(codec.getOutputBuffer(index)), info)
                }
                codec.releaseOutputBuffer(index, false)
            }
            muxer.stop()
        }

        private companion object {
            const val MILLIS = 1000
        }
    }

@Module
@InstallIn(SingletonComponent::class)
interface DevTuneModule {
    @Binds
    fun tune(impl: DeviceDevTune): DevTune
}
