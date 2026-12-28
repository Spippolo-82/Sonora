@file:androidx.annotation.OptIn(UnstableApi::class)

package io.sonora.player.media3

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import io.sonora.core.spi.eq.Crossfeed
import io.sonora.core.spi.eq.EqCurve
import io.sonora.player.ParametricEqControl
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/** The parametric curve of [control] on float or 16-bit PCM, a cascade of biquads per channel with the curve's preamp, then its crossfeed on stereo and a peak limiter. */
internal class ParametricEqProcessor(private val control: ParametricEqControl) : BaseAudioProcessor() {
    private val join = SongJoin()
    private var built: EqCurve? = null
    private var coefficients = DoubleArray(0)
    private var state = DoubleArray(0)
    private var gain = 1.0
    private var frame = DoubleArray(0)
    private var crossfeed: Crossfeed? = null
    private var feedGain = 0.0
    private var feedPole = 0.0
    private var feedTrim = 1.0
    private var lowLeft = 0.0
    private var lowRight = 0.0
    private var limiterGain = 1.0
    private var limiterRelease = 0.0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val taken = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT || inputAudioFormat.encoding == C.ENCODING_PCM_16BIT
        return if (taken) inputAudioFormat else AudioFormat.NOT_SET
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val out = replaceOutputBuffer(remaining)
        val paused = control.paused
        val curve = control.curve.takeUnless { paused }
        val channels = inputAudioFormat.channelCount
        val feed = control.crossfeed.takeIf { !paused && channels == 2 && it != Crossfeed.Off }
        val float = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val frameBytes = inputAudioFormat.bytesPerFrame
        if ((curve == null && feed == null) || channels <= 0 || remaining % frameBytes != 0) {
            out.put(inputBuffer)
            out.flip()
            return
        }
        if (curve !== built || frame.size != channels) build(curve, channels)
        if (feed !== crossfeed) crossfeed(feed)
        val filters = coefficients.size / COEFFICIENTS
        val coef = coefficients
        val z = state
        val frame = frame
        while (inputBuffer.remaining() >= frameBytes) {
            for (channel in 0 until channels) {
                var x = (if (float) inputBuffer.float * INT16_SCALE else inputBuffer.short.toDouble()) * gain
                var s = channel * filters * 2
                var c = 0
                repeat(filters) {
                    val y = coef[c] * x + z[s]
                    z[s] = coef[c + 1] * x - coef[c + 3] * y + z[s + 1]
                    z[s + 1] = coef[c + 2] * x - coef[c + 4] * y
                    x = y
                    s += 2
                    c += COEFFICIENTS
                }
                frame[channel] = x
            }
            if (feed != null) {
                lowLeft += feedPole * (frame[0] - lowLeft)
                lowRight += feedPole * (frame[1] - lowRight)
                val left = (frame[0] + feedGain * lowRight) * feedTrim
                frame[1] = (frame[1] + feedGain * lowLeft) * feedTrim
                frame[0] = left
            }
            var peak = 0.0
            for (channel in 0 until channels) peak = max(peak, abs(frame[channel]))
            val target = if (peak > LIMIT) LIMIT / peak else 1.0
            limiterGain = if (target < limiterGain) target else limiterGain + (target - limiterGain) * limiterRelease
            for (channel in 0 until channels) {
                val y = frame[channel] * limiterGain
                if (float) out.putFloat((y / INT16_SCALE).toFloat()) else out.putShort(y.roundToInt().toShort())
            }
        }
        // Denormals left by a song's silence would slow every later sample down.
        for (i in z.indices) if (abs(z[i]) < 1e-18) z[i] = 0.0
        if (abs(lowLeft) < 1e-18) lowLeft = 0.0
        if (abs(lowRight) < 1e-18) lowRight = 0.0
        out.flip()
    }

    /** Each ear also gets the other channel, low-passed and quieter; the trim keeps a centred bass at its level. */
    private fun crossfeed(level: Crossfeed?) {
        crossfeed = level
        lowLeft = 0.0
        lowRight = 0.0
        if (level == null) return
        feedGain = 10.0.pow(level.feedDb / 20.0)
        feedPole = 1.0 - exp(-2.0 * PI * level.cutoffHz / inputAudioFormat.sampleRate)
        feedTrim = 1.0 / (1.0 + feedGain)
    }

    private fun build(curve: EqCurve?, channels: Int) {
        val rate = inputAudioFormat.sampleRate
        val filters = curve?.filters.orEmpty().take(EqCurve.MAX_FILTERS)
        coefficients = DoubleArray(filters.size * COEFFICIENTS).also { all ->
            filters.forEachIndexed { i, filter -> filter.coefficients(rate).copyInto(all, i * COEFFICIENTS) }
        }
        if (state.size != channels * filters.size * 2) state = DoubleArray(channels * filters.size * 2)
        gain = if (curve == null) 1.0 else 10.0.pow(curve.preampDb.coerceIn(-24f, 12f) / 20.0)
        if (frame.size != channels) frame = DoubleArray(channels)
        built = curve
    }

    override fun onQueueEndOfStream() = join.ended(inputAudioFormat)

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        if (join.carriesOn(inputAudioFormat)) return
        // The filters depend on the sample rate, which may be another one from here on.
        built = null
        crossfeed = null
        limiterRelease = 1.0 - exp(-1.0 / (LIMITER_RELEASE_S * inputAudioFormat.sampleRate))
        state.fill(0.0)
        lowLeft = 0.0
        lowRight = 0.0
        limiterGain = 1.0
    }

    override fun onReset() {
        state.fill(0.0)
        limiterGain = 1.0
        built = null
        crossfeed = null
    }

    private companion object {
        const val COEFFICIENTS = 5

        /** Float samples are filtered on the 16-bit scale [LIMIT] is on. */
        const val INT16_SCALE = 32768.0

        /** As upstream's limiter after the ten bands (`audio_fx.c`): -0.18 dBFS, and as quick to let go. */
        const val LIMIT = 32112.0
        const val LIMITER_RELEASE_S = 0.08
    }
}
