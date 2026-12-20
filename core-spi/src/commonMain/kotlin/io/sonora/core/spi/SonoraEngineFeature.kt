package io.sonora.core.spi

/** Sonora's own playback engine for device and server songs, on platforms that ship it beside upstream's. */
interface SonoraEngineFeature : AppFeatureComponent {
    /** Whether it is the engine playing since the app started; the user's choice applies at the next start. */
    val active: Boolean

    /** The silence at the start and at the end of the song played from [uri], for fades that follow the sound. */
    fun setSilences(uri: String, leadMs: Long, tailMs: Long)

    fun clearSilences()
}
