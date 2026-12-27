package io.sonora.core.spi

import io.sonora.core.model.TrackGain

/** [key] names this version of the file (another one once it is edited); [uri] is where its audio is read (`file:`, `content:`). */
data class SongGainRequest(val key: String, val uri: String, val durationMs: Long?)

/** The ReplayGain of songs on the device: the one in their tags, else measured once and kept. */
interface SongGainFeature : AppFeatureComponent {
    /** Null when the file has no such tag and cannot be measured: too long, silent or unreadable. */
    suspend fun gain(request: SongGainRequest): TrackGain?
}
