package io.sonora.ui.eq

import io.sonora.core.spi.eq.EqFilter
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

internal fun frequencyLabel(hz: Float): String = if (hz >= 1000f) "${decimals(hz / 1000f, 2)} kHz" else "${hz.roundToInt()} Hz"

internal fun gainLabel(db: Float): String {
    val text = decimals(abs(db), 1)
    return when {
        text == "0" -> "0"
        db > 0 -> "+$text"
        else -> "−$text"
    }
}

/** [value] with up to [places] decimals, none where they are zeros. */
internal fun decimals(value: Float, places: Int): String {
    val scale = 10f.pow(places)
    val rounded = (value * scale).roundToInt()
    val whole = rounded / scale.toInt()
    val rest = abs(rounded % scale.toInt())
    if (rest == 0) return whole.toString()
    val sign = if (rounded < 0 && whole == 0) "-" else ""
    return "$sign$whole.${rest.toString().padStart(places, '0').trimEnd('0')}"
}

/** 0..1 along the chart and the frequency slider: octaves from 20 Hz to 20 kHz take the same room. */
internal fun frequencyFraction(hz: Float): Float =
    (ln(hz.coerceIn(EqFilter.MIN_HZ, EqFilter.MAX_HZ) / EqFilter.MIN_HZ) / ln(EqFilter.MAX_HZ / EqFilter.MIN_HZ))

internal fun frequencyAt(fraction: Float): Float {
    val hz = EqFilter.MIN_HZ * (EqFilter.MAX_HZ / EqFilter.MIN_HZ).pow(fraction.coerceIn(0f, 1f))
    return if (hz >= 1000f) (hz / 10f).roundToInt() * 10f else hz.roundToInt().toFloat()
}

internal fun qFraction(q: Float): Float = ln(q.coerceIn(EqFilter.MIN_Q, EqFilter.MAX_Q) / EqFilter.MIN_Q) / ln(EqFilter.MAX_Q / EqFilter.MIN_Q)

internal fun qAt(fraction: Float): Float =
    ((EqFilter.MIN_Q * (EqFilter.MAX_Q / EqFilter.MIN_Q).pow(fraction.coerceIn(0f, 1f))) * 100f).roundToInt() / 100f

internal fun roundedGain(db: Float): Float = (db.coerceIn(-EqFilter.MAX_GAIN_DB, EqFilter.MAX_GAIN_DB) * 10f).roundToInt() / 10f
