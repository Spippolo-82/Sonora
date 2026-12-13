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

    /** Adds [source], replacing an instance with the same id in its place. */
    fun register(source: MusicSourceExtension) = sources.update { list ->
        val at = list.indexOfFirst { it.id == source.id }
        if (at < 0) list + source else list.toMutableList().also { it[at] = source }
    }

    fun unregister(id: String) = sources.update { list -> list.filterNot { it.id == id } }

    operator fun get(id: String): MusicSourceExtension? = sources.value.firstOrNull { it.id == id }

    fun sourceFor(uri: MediaUri): MusicSourceExtension? =
        sources.value.firstOrNull { it.id == uri.instanceId && it.sourceType == uri.sourceType }

    inline fun <reified T : SourceCapability> sourcesWith(): List<MusicSourceExtension> = activeSources.value.filter { it.has<T>() }

    inline fun <reified T : SourceCapability> observeSourcesWith(): Flow<List<MusicSourceExtension>> =
        activeSources.map { list -> list.filter { it.has<T>() } }.distinctUntilChanged()
}
