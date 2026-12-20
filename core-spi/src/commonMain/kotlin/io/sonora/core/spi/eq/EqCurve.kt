package io.sonora.core.spi.eq

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class EqFilterType { Peak, LowShelf, HighShelf }

/** One band of a parametric equalizer. */
data class EqFilter(val type: EqFilterType, val frequencyHz: Float, val gainDb: Float, val q: Float) {
    /** The band as a biquad at [sampleRate]: b0, b1, b2, a1, a2, with a0 divided out. */
    fun coefficients(sampleRate: Int): DoubleArray {
        val a = 10.0.pow(gainDb.coerceIn(-MAX_GAIN_DB, MAX_GAIN_DB) / 40.0)
        val w0 = 2 * PI * frequencyHz.toDouble().coerceIn(MIN_HZ.toDouble(), sampleRate * 0.45) / sampleRate
        val cosW = cos(w0)
        val alpha = sin(w0) / (2 * q.toDouble().coerceIn(MIN_Q.toDouble(), MAX_Q.toDouble()))
        val shelf = 2 * sqrt(a) * alpha
        val b0: Double
        val b1: Double
        val b2: Double
        val a0: Double
        val a1: Double
        val a2: Double
        when (type) {
            EqFilterType.Peak -> {
                b0 = 1 + alpha * a
                b1 = -2 * cosW
                b2 = 1 - alpha * a
                a0 = 1 + alpha / a
                a1 = -2 * cosW
                a2 = 1 - alpha / a
            }
            EqFilterType.LowShelf -> {
                b0 = a * ((a + 1) - (a - 1) * cosW + shelf)
                b1 = 2 * a * ((a - 1) - (a + 1) * cosW)
                b2 = a * ((a + 1) - (a - 1) * cosW - shelf)
                a0 = (a + 1) + (a - 1) * cosW + shelf
                a1 = -2 * ((a - 1) + (a + 1) * cosW)
                a2 = (a + 1) + (a - 1) * cosW - shelf
            }
            EqFilterType.HighShelf -> {
                b0 = a * ((a + 1) + (a - 1) * cosW + shelf)
                b1 = -2 * a * ((a - 1) + (a + 1) * cosW)
                b2 = a * ((a + 1) + (a - 1) * cosW - shelf)
                a0 = (a + 1) - (a - 1) * cosW + shelf
                a1 = 2 * ((a - 1) - (a + 1) * cosW)
                a2 = (a + 1) - (a - 1) * cosW - shelf
            }
        }
        return doubleArrayOf(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    companion object {
        const val MIN_HZ = 20f
        const val MAX_HZ = 20_000f
        const val MAX_GAIN_DB = 15f
        const val MIN_Q = 0.1f
        const val MAX_Q = 10f
    }
}

/** A parametric equalizer: its bands and the level it lowers the song by so the raised ones do not clip. */
data class EqCurve(val filters: List<EqFilter> = emptyList(), val preampDb: Float = 0f) {
    /** What the bands do to [frequencyHz], in dB, without the preamp. */
    fun gainDbAt(frequencyHz: Float, sampleRate: Int = REFERENCE_RATE): Float {
        val w = 2 * PI * frequencyHz / sampleRate
        val cos1 = cos(w)
        val cos2 = cos(2 * w)
        var db = 0.0
        for (filter in filters) {
            val (b0, b1, b2, a1, a2) = filter.coefficients(sampleRate)
            val num = b0 * b0 + b1 * b1 + b2 * b2 + 2 * (b0 * b1 + b1 * b2) * cos1 + 2 * b0 * b2 * cos2
            val den = 1 + a1 * a1 + a2 * a2 + 2 * (a1 + a1 * a2) * cos1 + 2 * a2 * cos2
            if (num > 0 && den > 0) db += 10 * log10(num / den)
        }
        return db.toFloat()
    }

    companion object {
        const val REFERENCE_RATE = 48_000
        const val MAX_FILTERS = 12
    }
}

private operator fun DoubleArray.component1() = this[0]
private operator fun DoubleArray.component2() = this[1]
private operator fun DoubleArray.component3() = this[2]
private operator fun DoubleArray.component4() = this[3]
private operator fun DoubleArray.component5() = this[4]
