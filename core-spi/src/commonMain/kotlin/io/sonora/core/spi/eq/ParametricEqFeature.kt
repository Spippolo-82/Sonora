package io.sonora.core.spi.eq

import io.sonora.core.spi.AppFeatureComponent
import kotlinx.coroutines.flow.StateFlow

enum class AudioOutputKind { Phone, Wired, Bluetooth, Usb, Other }

/** Where the sound goes: [id] tells one pair of headphones from another across connections. */
data class AudioOutput(val id: String, val name: String, val kind: AudioOutputKind)

/**
 * How much of each channel headphones also play in the other ear, low-passed, as speakers in a room do:
 * [feedDb] is the level of what crosses over, [cutoffHz] where it starts to fade.
 */
enum class Crossfeed(val feedDb: Float, val cutoffHz: Float) {
    Off(0f, 0f),
    Light(-9.5f, 650f),
    Medium(-6f, 700f),
    Strong(-4.5f, 700f),
}

/**
 * An output's equalizer. [bands] are the ten fixed bands' gains, null until the equalizer has been seen with this
 * profile; [headphone] names the measured correction the [curve] came from, [edited] once the user changed it.
 */
data class EqProfile(
    val parametric: Boolean = false,
    val curve: EqCurve = EqCurve(),
    val headphone: String? = null,
    val edited: Boolean = false,
    val bands: List<Float>? = null,
    val crossfeed: Crossfeed = Crossfeed.Off,
)

data class EqOutputProfile(val output: AudioOutput, val profile: EqProfile)

/** [profile] is the one in use: [output]'s own while [perOutput], else the one every output shares. */
data class EqState(
    val output: AudioOutput,
    val perOutput: Boolean,
    val profile: EqProfile,
    val known: List<EqOutputProfile>,
) {
    /** Changes when another profile takes over. */
    val key: String get() = if (perOutput) output.id else SHARED

    companion object {
        const val SHARED = "*"
    }
}

/** A pair of headphones with a measured correction: [path] is where its files are. */
data class HeadphoneMatch(val name: String, val source: String, val form: String, val path: String)

/** The parametric equalizer of Sonora's engine, its headphone corrections and its profile per output. */
interface ParametricEqFeature : AppFeatureComponent {
    val state: StateFlow<EqState>

    /** True while the in-app sound effects are off: the curve is kept and not applied. */
    var bypass: Boolean

    fun setParametric(on: Boolean)

    fun setCurve(curve: EqCurve)

    /** Keeps the ten bands' gains with the profile in use. */
    fun setBands(bands: List<Float>)

    fun setCrossfeed(level: Crossfeed)

    fun setPerOutput(on: Boolean)

    fun forget(outputId: String)

    /** The headphones matching [query]; throws what the download of the list threw. */
    suspend fun searchHeadphones(query: String): List<HeadphoneMatch>

    /** Fills the profile in use with [match]'s correction; throws what its download threw. */
    suspend fun applyHeadphone(match: HeadphoneMatch)
}
