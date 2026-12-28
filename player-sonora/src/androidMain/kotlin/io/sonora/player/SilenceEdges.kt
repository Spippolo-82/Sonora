package io.sonora.player

import androidx.media3.common.MediaItem
import io.sonora.core.spi.SonoraEngineFeature
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

internal class Edges(val leadMs: Long, val tailMs: Long)

/** What the app tells the engine: the measured silence at the ends of the songs about to play, by uri, and the user's choices. */
class SilenceEdges(override val active: Boolean) : SonoraEngineFeature {
    private val byUri = ConcurrentHashMap<String, Edges>()

    override fun setSilences(uri: String, leadMs: Long, tailMs: Long) {
        if (byUri.size >= MAX_ENTRIES) byUri.clear()
        byUri[uri.toPlayableUri().toString()] = Edges(leadMs.coerceIn(0L, MAX_SKIP_MS), tailMs.coerceIn(0L, MAX_SKIP_MS))
    }

    override fun clearSilences() = byUri.clear()

    override val upcoming = MutableStateFlow<String?>(null)

    @Volatile
    override var smartFades: Boolean = false

    @Volatile
    override var skipSilence: Boolean = false

    override val energySaverAvailable = MutableStateFlow(false)

    internal val saver = MutableStateFlow(false)
    override var energySaver: Boolean by saver::value

    override val chipPlaying = MutableStateFlow(false)

    internal val outputChanges = MutableStateFlow(0)

    /** The sound now goes, or may go, somewhere else: the audio chip may work there. */
    fun outputChanged() = outputChanges.update { it + 1 }

    internal fun of(item: MediaItem): Edges? = item.localConfiguration?.uri?.toString()?.let(byUri::get)

    private companion object {
        const val MAX_ENTRIES = 64

        /** A longer silence is part of the record (a hidden track's gap, a quiet intro), not something to cut. */
        const val MAX_SKIP_MS = 20_000L
    }
}
