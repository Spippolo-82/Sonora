@file:androidx.annotation.OptIn(UnstableApi::class)

package io.sonora.player.media3

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.source.MediaSource.MediaPeriodId
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val INT16_SCALE = 1f / 32768f
private const val INT24_SCALE = 1f / 8388608f
private const val INT32_SCALE = 1f / 2147483648f

/**
 * Brings mono and stereo songs to the effects as float PCM, whatever they were decoded to, so nothing between the
 * decoder and the output rounds a 24-bit song to 16 bits.
 *
 * `DefaultAudioSink` leaves its processors out when it outputs float, and rounds to 16 bits before them when it does
 * not. A song with more bits is therefore declared to it as 16-bit PCM of the same frame size ([carry]), which it hands
 * on untouched, and this processor reads the bytes back as what they are.
 */
internal class FloatPcmProcessor : BaseAudioProcessor() {
    /** Off once the phone refused a float output: songs then go through as 16-bit PCM. */
    @Volatile var enabled = true

    private var carried: AudioFormat? = null
    private var pendingEncoding = C.ENCODING_INVALID
    private var encoding = C.ENCODING_INVALID

    /** [format] as the sink is to be told, right before it is configured with it. */
    fun carry(format: Format): Format {
        carried = null
        if (!enabled || format.channelCount !in 1..2 || format.pcmEncoding !in CARRIED) return format
        val frameBytes = Util.getPcmFrameSize(format.pcmEncoding, format.channelCount)
        if (frameBytes % 2 != 0) return format
        carried = AudioFormat(format.sampleRate, format.channelCount, format.pcmEncoding)
        return format.buildUpon()
            .setPcmEncoding(C.ENCODING_PCM_16BIT)
            .setChannelCount(frameBytes / 2)
            .setChannelMask(Format.NO_VALUE)
            .build()
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val source = carried ?: inputAudioFormat
        if (!enabled || source.channelCount !in 1..2) return AudioFormat.NOT_SET
        pendingEncoding = source.encoding
        return AudioFormat(source.sampleRate, source.channelCount, C.ENCODING_PCM_FLOAT)
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        encoding = pendingEncoding
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val sampleBytes = Util.getByteDepth(encoding)
        val out = replaceOutputBuffer(remaining / sampleBytes * Float.SIZE_BYTES)
        val order = inputBuffer.order()
        when (encoding) {
            C.ENCODING_PCM_16BIT -> while (inputBuffer.remaining() >= 2) out.putFloat(inputBuffer.short * INT16_SCALE)
            C.ENCODING_PCM_FLOAT -> out.put(inputBuffer)
            C.ENCODING_PCM_24BIT -> while (inputBuffer.remaining() >= 3) {
                val low = inputBuffer.get().toInt() and 0xff
                val mid = inputBuffer.get().toInt() and 0xff
                out.putFloat((inputBuffer.get().toInt() shl 16 or (mid shl 8) or low) * INT24_SCALE)
            }
            C.ENCODING_PCM_24BIT_BIG_ENDIAN -> while (inputBuffer.remaining() >= 3) {
                val high = inputBuffer.get().toInt()
                val mid = inputBuffer.get().toInt() and 0xff
                out.putFloat((high shl 16 or (mid shl 8) or (inputBuffer.get().toInt() and 0xff)) * INT24_SCALE)
            }
            C.ENCODING_PCM_32BIT -> while (inputBuffer.remaining() >= 4) out.putFloat(inputBuffer.int * INT32_SCALE)
            C.ENCODING_PCM_32BIT_BIG_ENDIAN -> {
                inputBuffer.order(ByteOrder.BIG_ENDIAN)
                while (inputBuffer.remaining() >= 4) out.putFloat(inputBuffer.int * INT32_SCALE)
                inputBuffer.order(order)
            }
            else -> error("unexpected PCM encoding $encoding")
        }
        out.flip()
    }

    private companion object {
        val CARRIED = setOf(
            C.ENCODING_PCM_FLOAT,
            C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_24BIT_BIG_ENDIAN,
            C.ENCODING_PCM_32BIT,
            C.ENCODING_PCM_32BIT_BIG_ENDIAN,
        )
    }
}

/**
 * The sink [pcm] works in: it asks the decoders for float, declares the songs as [FloatPcmProcessor.carry] says and,
 * on a phone that refuses a float output, goes back to 16-bit PCM without the song failing. [onSong] hears which song
 * the output is fed next and whether it was decoded, [onRefused] which one the audio chip did not take, [log] tells
 * what came out of the decoder and what the output was opened with.
 */
internal class FloatPcmSink(
    sink: AudioSink,
    private val pcm: FloatPcmProcessor,
    private val onSong: (MediaPeriodId?, decoded: Boolean) -> Unit,
    private val onRefused: (MediaPeriodId?) -> Unit,
    private val log: ((String, Throwable?) -> Unit)?,
) : ForwardingAudioSink(sink) {
    private var config: AudioSink.AudioSinkConfig? = null
    private var told: String? = null

    override fun getFormatSupport(format: Format): Int =
        if (pcm.enabled && format.pcmEncoding == C.ENCODING_PCM_FLOAT && format.channelCount in 1..2) {
            AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
        } else {
            super.getFormatSupport(format)
        }

    override fun supportsFormat(format: Format): Boolean = getFormatSupport(format) != AudioSink.SINK_FORMAT_UNSUPPORTED

    override fun configure(config: AudioSink.AudioSinkConfig) {
        this.config = config
        onSong(config.mediaPeriodId, config.format.pcmEncoding != Format.NO_VALUE)
        super.configure(
            AudioSink.AudioSinkConfig.Builder(if (config.outputChannelMapping == null) pcm.carry(config.format) else config.format)
                .setOutputChannelMapping(config.outputChannelMapping)
                .setTimeline(config.timeline)
                .setMediaPeriodId(config.mediaPeriodId)
                .build(),
        )
        tell(config.format)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean = try {
        super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    } catch (refused: AudioSink.InitializationException) {
        val config = config
        if (config != null && config.format.pcmEncoding == Format.NO_VALUE) {
            log?.invoke("the audio chip refused the song: the processor plays until the output changes", refused)
            onRefused(config.mediaPeriodId)
        }
        if (config == null || !pcm.enabled || config.format.pcmEncoding == Format.NO_VALUE || config.format.channelCount !in 1..2) throw refused
        log?.invoke("the phone refused a float output, back to 16-bit PCM", refused)
        pcm.enabled = false
        configure(config)
        false
    }

    private fun tell(format: Format) {
        if (log == null) return
        if (format.pcmEncoding == Format.NO_VALUE) {
            told = null
            log.invoke("handed undecoded to the audio chip: ${format.sampleMimeType} ${format.sampleRate}Hz", null)
            return
        }
        val decoded = if (format.pcmEncoding == C.ENCODING_PCM_FLOAT) "float" else "${Util.getByteDepth(format.pcmEncoding) * 8}-bit"
        val line = "decoded to $decoded ${format.sampleRate}Hz ${format.channelCount}ch, float effects=${pcm.enabled && format.channelCount in 1..2}"
        if (line != told) log.invoke(line, null)
        told = line
    }
}
