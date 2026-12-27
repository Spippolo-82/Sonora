package io.sonora.feature.waveform

import okio.BufferedSource
import okio.IOException
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

internal const val LOUDNESS_RATE = 48_000

/** [lufs] is null for a song with nothing above the gate; [peak] is 0..1. */
internal class Loudness(val lufs: Double?, val peak: Double)

/** The integrated loudness (ITU-R BS.1770-4) and the sample peak of the 16-bit WAV stream at [LOUDNESS_RATE] in [source]. */
internal fun loudnessOf(source: BufferedSource): Loudness {
    val channels = channelsAtData(source)
    val weights = DoubleArray(channels) { channelWeight(it, channels) }
    val filters = Array(channels) { KWeighting() }
    val steps = StepEnergies()
    var peak = 0
    var energy = 0.0
    var frames = 0
    while (source.request(2L * channels)) {
        for (channel in 0 until channels) {
            val sample = source.readShortLe().toInt()
            peak = max(peak, abs(sample))
            val weighted = filters[channel].next(sample / 32768.0)
            energy += weights[channel] * weighted * weighted
        }
        if (++frames == STEP_FRAMES) {
            steps.add(energy / STEP_FRAMES)
            energy = 0.0
            frames = 0
        }
    }
    return Loudness(steps.integrated(), (peak / 32768.0).coerceAtMost(1.0))
}

/** The mean energy of each 100 ms; four in a row are a gating block. */
private class StepEnergies {
    private var values = DoubleArray(4096)
    private var count = 0

    fun add(value: Double) {
        if (count == values.size) values = values.copyOf(count * 2)
        values[count++] = value
    }

    fun integrated(): Double? {
        val blocks = DoubleArray(max(0, count - 3)) { (values[it] + values[it + 1] + values[it + 2] + values[it + 3]) / 4 }
        val audible = blocks.filter { it > energyOf(ABSOLUTE_GATE_LUFS) }
        if (audible.isEmpty()) return null
        val gate = audible.average() * 10.0.pow(RELATIVE_GATE_DB / 10)
        return lufsOf(audible.filter { it > gate }.average())
    }

    private fun lufsOf(energy: Double) = -0.691 + 10 * log10(energy)

    private fun energyOf(lufs: Double) = 10.0.pow((lufs + 0.691) / 10)
}

/** The two filters of BS.1770 at 48 kHz: the head's high shelf, then the low cut. */
private class KWeighting {
    private var a1 = 0.0
    private var a2 = 0.0
    private var b1 = 0.0
    private var b2 = 0.0

    fun next(x: Double): Double {
        val shelf = 1.53512485958697 * x + a1
        a1 = -2.69169618940638 * x + 1.69065929318241 * shelf + a2
        a2 = 1.19839281085285 * x - 0.73248077421585 * shelf
        val out = shelf + b1
        b1 = -2 * shelf + 1.99004745483398 * out + b2
        b2 = shelf - 0.99007225036621 * out
        return out
    }
}

/** In WAV order a 5.1 song has its bass channel fourth, which does not count, and its surrounds last, which count more. */
private fun channelWeight(channel: Int, channels: Int): Double = when {
    channels < 6 || channel < 3 -> 1.0
    channel == 3 -> 0.0
    else -> 1.41
}

/** Skips to the samples and tells how many channels they have. */
private fun channelsAtData(source: BufferedSource): Int {
    if (!source.request(12)) throw IOException("ffmpeg gave no audio")
    source.skip(12)
    var channels = 0
    while (source.request(8)) {
        val id = source.readUtf8(4)
        val size = source.readIntLe().toLong() and 0xFFFFFFFFL
        if (id == "data") {
            if (channels <= 0) throw IOException("the WAV stream names no channels")
            return channels
        }
        if (!source.request(size)) break
        if (id == "fmt ") {
            source.skip(2)
            channels = source.readShortLe().toInt()
            source.skip(size - 4)
        } else {
            source.skip(size)
        }
    }
    throw IOException("the WAV stream has no samples")
}

private const val STEP_FRAMES = LOUDNESS_RATE / 10
private const val ABSOLUTE_GATE_LUFS = -70.0
private const val RELATIVE_GATE_DB = -10.0
