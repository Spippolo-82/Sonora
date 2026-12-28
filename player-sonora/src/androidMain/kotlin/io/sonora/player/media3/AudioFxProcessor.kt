@file:androidx.annotation.OptIn(UnstableApi::class)

package io.sonora.player.media3

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import io.sonora.mse.AudioFxFloat
import io.ymusic.mse.AudioFxNative
import java.nio.ByteBuffer

/**
 * Tells a flush between two songs from a seek's: the first follows the end of the stream and keeps the effects' memory,
 * so a record that runs from one song into the next does not click there.
 */
internal class SongJoin {
    private var endedFormat: AudioFormat? = null

    fun ended(format: AudioFormat) {
        endedFormat = format
    }

    /** Asked once per flush, with the format of what comes next. */
    fun carriesOn(format: AudioFormat): Boolean = (endedFormat == format).also { endedFormat = null }
}

/**
 * MSE-style stretch then color on ExoPlayer PCM. Volume stays on `ExoPlayer.volume`.
 * Video still follows [PlaybackParameters.speed] on the renderer.
 */
internal class AudioFxProcessor(private val handle: Long) : BaseAudioProcessor() {
    private val join = SongJoin()

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val taken = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT || inputAudioFormat.encoding == C.ENCODING_PCM_16BIT
        return if (taken && inputAudioFormat.channelCount in 1..2) inputAudioFormat else AudioFormat.NOT_SET
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val ch = outputAudioFormat.channelCount
        val float = outputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val frame = outputAudioFormat.bytesPerFrame
        if (frame <= 0 || remaining % frame != 0) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }
        val inFrames = remaining / frame
        val inPos = inputBuffer.position()
        if (handle == 0L) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }
        val cap = (inFrames * 4 + 1024).coerceAtLeast(inFrames)
        val out = replaceOutputBuffer(cap * frame)
        val nout = if (float) {
            AudioFxFloat.stretch(handle, inputBuffer, inPos, inFrames, out, cap, ch)
        } else {
            AudioFxNative.stretch(handle, inputBuffer, inPos, inFrames, out, 0, cap, ch)
        }
        inputBuffer.position(inPos + remaining)
        if (nout <= 0) {
            out.limit(0)
            return
        }
        out.position(0)
        out.limit(nout * frame)
        if (float) AudioFxFloat.color(handle, out, nout, ch) else AudioFxNative.color(handle, out, 0, nout, ch)
    }

    override fun onQueueEndOfStream() = join.ended(inputAudioFormat)

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        if (join.carriesOn(inputAudioFormat) || handle == 0L) return
        if (inputAudioFormat.sampleRate > 0) AudioFxNative.setRate(handle, inputAudioFormat.sampleRate)
        AudioFxNative.reset(handle)
    }

    override fun onReset() {
        if (handle != 0L) AudioFxNative.reset(handle)
    }

    fun applyRate(speed: Float, pitch: Float) {
        if (handle == 0L) return
        AudioFxNative.setSpeed(handle, speed.coerceIn(0.25f, 4f))
        AudioFxNative.setPitch(handle, pitch.coerceIn(0.5f, 2f))
    }
}

/** Float PCM, then C stretch/pitch + EQ, then the parametric curve when the engine was given one to follow. */
internal class AudioFxProcessorChain(
    pcm: FloatPcmProcessor,
    private val fx: AudioFxProcessor,
    parametric: ParametricEqProcessor? = null,
) : AudioProcessorChain {
    private val processors: Array<AudioProcessor> = listOfNotNull(pcm, fx, parametric).toTypedArray()
    private var speed = 1f

    override fun getAudioProcessors(): Array<AudioProcessor> = processors

    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters {
        speed = playbackParameters.speed.coerceIn(0.25f, 4f)
        fx.applyRate(speed, playbackParameters.pitch)
        return playbackParameters
    }

    /** The engine skips silence between songs on its own (`SilenceEdges`), never inside one. */
    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean = false

    override fun getMediaDuration(playoutDuration: Long): Long =
        if (speed == 1f) playoutDuration else (playoutDuration * speed.toDouble()).toLong()

    override fun getSkippedOutputFrameCount(): Long = 0L
}

/**
 * Measures how far the processed (colored) PCM runs ahead of what the AudioTrack is playing, so the
 * spectrum can read the window that is heard. Sampled on the playback thread, the only thread that
 * may touch the wrapped sink.
 */
internal class AudioFxTimingSink(sink: AudioSink) : ForwardingAudioSink(sink) {
    private var frameBytes = 0
    private var sampleRate = 0
    private var bufferPtsUs = C.TIME_UNSET
    private var bufferOrigin = 0

    @Volatile private var aheadUs = 0L

    @Volatile private var aheadStampNs = 0L

    @Volatile private var speed = 1f

    @Volatile private var rate = 0

    override fun configure(config: AudioSink.AudioSinkConfig) {
        val format = config.format
        frameBytes = if (format.pcmEncoding == Format.NO_VALUE || format.channelCount <= 0) {
            0
        } else {
            Util.getPcmFrameSize(format.pcmEncoding, format.channelCount)
        }
        sampleRate = format.sampleRate.coerceAtLeast(0)
        rate = sampleRate
        super.configure(config)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (presentationTimeUs != bufferPtsUs) {
            bufferPtsUs = presentationTimeUs
            bufferOrigin = buffer.position()
        }
        val handled = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        val heardUs = getCurrentPositionUs(false)
        if (frameBytes > 0 && sampleRate > 0 && heardUs != AudioSink.CURRENT_POSITION_NOT_SET) {
            val consumedFrames = (buffer.position() - bufferOrigin) / frameBytes
            val fedUs = presentationTimeUs + consumedFrames * 1_000_000L / sampleRate
            aheadUs = (fedUs - heardUs).coerceAtLeast(0L)
            aheadStampNs = System.nanoTime()
            speed = playbackParameters.speed.coerceIn(0.25f, 4f)
        }
        return handled
    }

    override fun flush() {
        super.flush()
        bufferPtsUs = C.TIME_UNSET
        aheadUs = 0L
        aheadStampNs = 0L
    }

    /** Output frames still queued ahead of the playhead; safe from any thread. */
    fun pendingFrames(): Int {
        val stamp = aheadStampNs
        val sampleRate = rate
        if (stamp == 0L || sampleRate <= 0) return 0
        val elapsedUs = (System.nanoTime() - stamp) / 1_000
        val pendingUs = (aheadUs / speed - elapsedUs).coerceAtLeast(0f)
        return (pendingUs * sampleRate / 1_000_000f).toInt()
    }
}
