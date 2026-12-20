@file:androidx.annotation.OptIn(UnstableApi::class)

package io.sonora.player.media3

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import io.sonora.core.spi.eq.EqCurve
import io.sonora.player.ParametricEqControl
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.pow

/** The parametric curve of [control] on 16-bit PCM: a cascade of biquads per channel, then the curve's preamp. */
internal class ParametricEqProcessor(private val control: ParametricEqControl) : BaseAudioProcessor() {
    private var built: EqCurve? = null
    private var coefficients = DoubleArray(0)
    private var state = DoubleArray(0)
    private var gain = 1.0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) return AudioFormat.NOT_SET
        built = null
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val out = replaceOutputBuffer(remaining)
        val curve = control.curve
        val channels = inputAudioFormat.channelCount
        if (curve == null || channels <= 0 || remaining % (2 * channels) != 0) {
            out.put(inputBuffer)
            out.flip()
            return
        }
        if (curve !== built) build(curve, channels)
        val filters = coefficients.size / COEFFICIENTS
        val coef = coefficients
        val z = state
        while (inputBuffer.remaining() >= 2 * channels) {
            for (channel in 0 until channels) {
                var x = inputBuffer.short * gain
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
                out.putShort(x.coerceIn(-32768.0, 32767.0).toInt().toShort())
            }
        }
        // Denormals left by a song's silence would slow every later sample down.
        for (i in z.indices) if (abs(z[i]) < 1e-18) z[i] = 0.0
        out.flip()
    }

    private fun build(curve: EqCurve, channels: Int) {
        val rate = inputAudioFormat.sampleRate
        val filters = curve.filters.take(EqCurve.MAX_FILTERS)
        coefficients = DoubleArray(filters.size * COEFFICIENTS).also { all ->
            filters.forEachIndexed { i, filter -> filter.coefficients(rate).copyInto(all, i * COEFFICIENTS) }
        }
        if (state.size != channels * filters.size * 2) state = DoubleArray(channels * filters.size * 2)
        gain = 10.0.pow(curve.preampDb.coerceIn(-24f, 12f) / 20.0)
        built = curve
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        state.fill(0.0)
    }

    override fun onReset() {
        state.fill(0.0)
        built = null
    }

    private companion object {
        const val COEFFICIENTS = 5
    }
}
