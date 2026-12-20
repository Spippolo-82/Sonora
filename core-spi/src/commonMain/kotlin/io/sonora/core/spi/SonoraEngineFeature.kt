package io.sonora.core.spi

import kotlinx.coroutines.flow.StateFlow

/** Sonora's own playback engine for device and server songs, on platforms that ship it beside upstream's. */
interface SonoraEngineFeature : AppFeatureComponent {
    /** Whether it is the engine playing since the app started; the user's choice applies at the next start. */
    val active: Boolean

    /** The silence at the start and at the end of the song played from [uri], for fades that follow the sound. */
    fun setSilences(uri: String, leadMs: Long, tailMs: Long)

    fun clearSilences()

    /** The uri of the song the engine holds ready to follow the playing one, whatever the order of play. */
    val upcoming: StateFlow<String?>

    /** A crossfade ends where the outgoing song's sound does and starts the next song at its first sound. */
    var smartFades: Boolean

    /** Without a crossfade, the engine jumps over the silence between two songs. */
    var skipSilence: Boolean
}
