package io.sonora.core.spi

import kotlinx.coroutines.flow.Flow

/** A song's loudness over time: [levels] are 0..1, evenly spaced; the silences are those at its two ends. */
class Waveform(val levels: FloatArray, val durationMs: Long, val leadSilenceMs: Long, val tailSilenceMs: Long)

/** [key] names the song for good; [uri] is where its audio is read now (`file:`, `content:`, `http(s):`). */
data class WaveformRequest(val key: String, val uri: String)

/** Measured song profiles, where the platform ships ffmpeg. */
interface WaveformFeature : AppFeatureComponent {
    /** Null until the song is measured, and for good when it cannot be or the user's settings keep a stream unmeasured. */
    fun waveform(request: WaveformRequest): Flow<Waveform?>
}
