package io.sonora.core.spi

import io.sonora.core.model.MediaUri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class SourceRegistry {
    private val sources = MutableStateFlow<List<MusicSourceExtension>>(emptyList())

    val activeSources: StateFlow<List<MusicSourceExtension>> = sources.asStateFlow()

    /** Adds [source], replacing the instance with the same source type and id in its place. */
    fun register(source: MusicSourceExtension) = sources.update { list ->
        val at = list.indexOfFirst { it.sourceType == source.sourceType && it.id == source.id }
        if (at < 0) list + source else list.toMutableList().also { it[at] = source }
    }

    fun unregister(sourceType: String, id: String) =
        sources.update { list -> list.filterNot { it.sourceType == sourceType && it.id == id } }

    /** Instance ids are unique only within a source type: `local` and `youtube` both have `default`. */
    operator fun get(sourceType: String, id: String): MusicSourceExtension? =
        sources.value.firstOrNull { it.sourceType == sourceType && it.id == id }

    fun sourceFor(uri: MediaUri): MusicSourceExtension? = get(uri.sourceType, uri.instanceId)

    inline fun <reified T : SourceCapability> sourcesWith(): List<MusicSourceExtension> = activeSources.value.filter { it.has<T>() }

    inline fun <reified T : SourceCapability> observeSourcesWith(): Flow<List<MusicSourceExtension>> =
        activeSources.map { list -> list.filter { it.has<T>() } }.distinctUntilChanged()
}
