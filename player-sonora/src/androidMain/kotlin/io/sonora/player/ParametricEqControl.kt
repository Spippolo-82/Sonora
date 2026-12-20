package io.sonora.player

import io.sonora.core.spi.eq.EqCurve

/** The parametric curve Sonora's engine plays through; null leaves the ten bands in charge. */
class ParametricEqControl {
    @Volatile
    var curve: EqCurve? = null
        private set

    @Volatile
    internal var onModeChange: (() -> Unit)? = null

    fun set(curve: EqCurve?) {
        val modeChanged = (this.curve == null) != (curve == null)
        this.curve = curve
        if (modeChanged) onModeChange?.invoke()
    }
}
